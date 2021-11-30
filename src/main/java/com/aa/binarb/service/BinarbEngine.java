package com.aa.binarb.service;


import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.BinarbExecutionManager;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbEngine {
    private final SwapTransactionRepository transactionRepository;
    private final InstrumentRepository instrumentRepository;
    private final BinarbExecutionManager binarbExecutionManager;
    private final SwapPositionRepository swapPositionRepository;
    private final SwapPositionCustomRepository swapPositionCustomRepository;
    private final PriceRecorder priceRecorder;
    private final PriceRecordSupplier priceRecordSupplier;
    private final HealthMonitor healthMonitor;
    private final AuditService auditService;

    private Map<String, String> activePositions; // instrument.pair -> positionId
    private List<Instrument> instruments;

    @ReloadableValue("${binarb.engine.illiquid.diff}")
    private Integer ILLIQUID_DIFF;

    @ReloadableValue("${binarb.engine.illiquid.stop.minutes}")
    private Integer ILLIQUID_STOP_MINUTES;

    private final AtomicBoolean isRunning = new AtomicBoolean();

    @PostConstruct
    private void init() {
        activePositions = new HashMap<>();
        List<Instrument> instruments = instrumentRepository.findAll();
        Set<String> supportedPairs = instruments.stream().map(Instrument::getPair).collect(Collectors.toSet());

        List<SwapPosition> activePositionsList = swapPositionCustomRepository.getActivePositions();

        for (SwapPosition swapPosition : activePositionsList) {
            if (supportedPairs.contains(swapPosition.getInstrument())) {
                log.info("Active position {} with id {} has been restored on starting", swapPosition.getInstrument(), swapPosition.getId());
                activePositions.put(swapPosition.getInstrument(), swapPosition.getId());
            }
        }
    }

    public void start() {
        instruments = instrumentRepository.findAll();
        EngineStatus status = getStatus();
        if (status != EngineStatus.STOPPED) {
            throw new UnsupportedOperationException(String.format("Engine isn't stopped. Status: '%s'", status));
        } else {
            isRunning.set(true);
        }
        priceRecordSupplier.start(instruments);
        new Thread(() -> {
            while (isRunning.get()) {
                iterate();
            }

            if (!isRunning.get()) { // always true actually
                priceRecordSupplier.stop();
                healthMonitor.resetTimingStatistics();
            }
        }).start();
    }

    public void stop() {
        isRunning.set(false);
    }

    public EngineStatus getStatus() {
        if (isRunning.get()){
            return EngineStatus.RUNNING;
        } else {
            return EngineStatus.STOPPED;
        }
    }

    private void iterate() {
        StopWatch2 stopWatch = new StopWatch2();

        for (Instrument instrument : instruments) {
            try {
                if (isRunning.get()) {
                    SwapPosition activeSwapPosition = getActivePosition(instrument.getPair());
                    if (!healthMonitor.getIlliquidInstruments().containsKey(instrument.getPair()) ||
                            activeSwapPosition != null) { // omit any illiquid instrument but not the case when there is an active position in progress
                        processInstrument(instrument);
                    }
                }
            } catch (Exception e) {
                log.error("Exception during iterate binarb engine for Pair '{}'", instrument.getPair(), e);
            }
        }
        long iterationMillis = stopWatch.stop();
        healthMonitor.getCurrentEngineIterationTime().set(iterationMillis);
        healthMonitor.getMaxEngineIterationTime().getAndAccumulate(iterationMillis, Math::max);
        healthMonitor.getAvgEngineIterationTime().addAngGet(iterationMillis);

        checkIlliquidInstruments();
    }

    private void processInstrument(Instrument instrument) {
        SwapPosition activeSwapPosition = getActivePosition(instrument.getPair());
        long activePositionEntryTime = activeSwapPosition != null ? activeSwapPosition.getCreatedDate().getTime() : 0L;
        PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument, activePositionEntryTime);

        if (activeSwapPosition != null) {
            if (binarbExecutionManager.checkClosePosition(activeSwapPosition, priceRecord)) {
                log.info(String.format("got close condition for %s", instrument.getPair()));
                binarbExecutionManager.closePosition(activeSwapPosition, priceRecord);
            }
        } else {
            if (binarbExecutionManager.checkEntryPosition(priceRecord, instrument)) {
                priceRecordSupplier.onEntrySignal(priceRecord, instrument);
                log.info(String.format("got signal on %s", instrument.getPair()));
                SwapPosition newPosition = binarbExecutionManager.openPosition(instrument, priceRecord);
                activePositions.put(instrument.getPair(), newPosition.getId());
            }
        }
        priceRecorder.save(instrument.getPair(), priceRecord);
        healthMonitor.getCurrentDiffPercent().put(priceRecord.getInstrument(), priceRecord.calculateAndGetDiffPercent());
    }

    private void checkIlliquidInstruments() {
        Map<String, Long> illiquidInstruments = healthMonitor.getIlliquidInstruments();

        for (Instrument instrument : instruments) {
            String pair = instrument.getPair();
            if (illiquidInstruments.containsKey(pair)) {
                Long timeMarkedIlliquid = illiquidInstruments.get(pair);
                if ((System.currentTimeMillis() - timeMarkedIlliquid) / 60 / 1000 >= ILLIQUID_STOP_MINUTES){
                    healthMonitor.getCurrentDiffPercent().remove(pair);
                    priceRecordSupplier.subscribeInstruments(Collections.singletonList(instrument));
                    illiquidInstruments.remove(pair);
                }
            }
            else {
                double diff = healthMonitor.getCurrentDiffPercent().getOrDefault(pair, Double.POSITIVE_INFINITY);
                if (ILLIQUID_DIFF != null && diff < ILLIQUID_DIFF) {
                    auditService.audit(AuditType.ILLIQUID_INSTRUMENT, String.format("Instrument %s put to illiquid. Current diff %.2f", pair, diff), pair);
                    illiquidInstruments.putIfAbsent(pair, System.currentTimeMillis());
                    priceRecordSupplier.unsubscribeInstruments(Collections.singletonList(instrument));
                }
            }
        }
    }

    private SwapPosition getActivePosition(String pair) {
        String positionId = activePositions.get(pair);
        if (positionId != null) {
            handleActivePositions(pair, positionId);
            return swapPositionRepository.findById(positionId).orElse(null);
        } else {
            return null;
        }
    }

    private void handleActivePositions(String pair, String positionId) {
        SwapPosition swapPosition;

        // if position was deleted (by admin) from db
        Optional<SwapPosition> swapPositionOptional = swapPositionRepository.findById(positionId);
        if (!swapPositionOptional.isPresent()) {
            activePositions.remove(pair);
            return;
        } else {
            swapPosition = swapPositionOptional.get();
        }

        //  Temporarily commented.

//        // if entry transaction has "execution_reverted" error
//        if (!StringUtils.isEmpty(swapPosition.getEntryTransactionId())) {
//            SwapTransaction entryTransaction = transactionRepository.getById(swapPosition.getEntryTransactionId());
//            if (entryTransaction.getStatus().isError() && entryTransaction.getErrorReason().equalsIgnoreCase("execution_reverted")) {
//                swapPositionService.deleteById(positionId);
//                activePositions.remove(pair);
//                return;
//            }
//        }

        if (!StringUtils.isEmpty(swapPosition.getExitTransactionId())) {
            Optional<SwapTransaction> exitTransactionOptional = transactionRepository.findById(swapPosition.getExitTransactionId());
            if (exitTransactionOptional.isPresent()) {
                SwapTransaction exitTransaction = exitTransactionOptional.get();
                if (exitTransaction.getStatus().isAccomplished()) {
                    activePositions.remove(pair);
                }
            } else { // unlikely it's possible scenario, but let's log
                log.error("Unable to find exit transaction with id {} in database for active position of {}", swapPosition.getExitTransactionId(), pair);
                activePositions.remove(pair);
            }
        }
    }
}
