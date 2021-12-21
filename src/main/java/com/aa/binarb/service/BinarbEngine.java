package com.aa.binarb.service;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.BinarbExecutionManager;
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

    private final Map<String, String> activePositions = new HashMap<>(); // instrument.pair -> positionId
    private List<Instrument> instruments;

    private final AtomicBoolean isRunning = new AtomicBoolean();

    @PostConstruct
    private void init() {
        List<Instrument> instruments = instrumentRepository.findAll();
        List<String> filteredOut = new ArrayList<>();
        for (Iterator<Instrument> iterator = instruments.iterator(); iterator.hasNext(); ) {
            Instrument i = iterator.next();
            boolean filteredOutBool = ConfigurationConstants.SUPPORTED_QUOTE_CURRENCIES.stream().noneMatch(quoteCurrency -> i.getPair().endsWith(quoteCurrency));
            if (filteredOutBool) {
                filteredOut.add(i.getPair());
                iterator.remove();
            }
        }
        if (!filteredOut.isEmpty()) {
            log.info("following pairs will be excluded due to not consistent with SUPPORTED_QUOTE_CURRENCIES list {}", filteredOut);
        }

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
                    processInstrument(instrument);
                }
            } catch (Exception e) {
                log.error("Exception during iterate binarb engine for Pair '{}'", instrument.getPair(), e);
            }
        }
        long iterationMillis = stopWatch.stop();
        healthMonitor.getCurrentEngineIterationTime().set(iterationMillis);
        healthMonitor.getMaxEngineIterationTime().getAndAccumulate(iterationMillis, Math::max);
        healthMonitor.getAvgEngineIterationTime().addAngGet(iterationMillis);
    }

    private void processInstrument(Instrument instrument) {
        PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument);
        if (priceRecord == null) { // awaiting dexrt respond at least a single quote record
            return;
        }

        SwapPosition activeSwapPosition = getActivePosition(instrument.getPair());

        if (activeSwapPosition != null) {
            if (binarbExecutionManager.checkClosePosition(activeSwapPosition, priceRecord)) {
                log.info(String.format("got close condition for %s", instrument.getPair()));
                binarbExecutionManager.closePosition(activeSwapPosition, priceRecord, instrument);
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
        if (swapPositionOptional.isEmpty()) {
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
