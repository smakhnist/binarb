package com.aa.binarb.service;


import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.BinarbExecutionManager;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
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

    @ReloadableValue("${binarb.engine.thread.pool.size}")
    private Integer THREAD_POOL_SIZE;

    @ReloadableValue("${binarb.engine.illiquid.diff}")
    private Integer ILLIQUID_DIFF;

    @Value("${binarb.engine.illiquid.stop.minutes}")
    private Integer ILLIQUID_STOP_MINUTES;

    private Map<String, String> activePositions;
    private Map<String, Long> illiquidInsruments;
    private List<Instrument> instruments;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    @PostConstruct
    private void init() {
        activePositions = new HashMap<>();
        illiquidInsruments = new HashMap<>();
        List<Instrument> instruments = instrumentRepository.findAll();
        Set<String> supportedSymbols = instruments.stream().map(Instrument::getDatabankInstrument).collect(Collectors.toSet());

        List<SwapPosition> activePositionsList = swapPositionCustomRepository.getActivePositions();

        for (SwapPosition swapPosition : activePositionsList) {
            if (supportedSymbols.contains(swapPosition.getInstrument())) {
                log.info("Active position {} with id {} has been restored on starting", swapPosition.getInstrument(), swapPosition.getId());
                activePositions.put(swapPosition.getInstrument(), swapPosition.getId());
            }
        }
    }

    public void start() {
        instruments = instrumentRepository.findAll();
        if (isRunning.getAndSet(true)){
            throw new UnsupportedOperationException("Engine is already running");
        }
        new Thread(() -> {
            while (isRunning.get()) {
                iterate();
            }
        }).start();
    }

    public void stop(){
        isRunning.set(false);
    }

    public boolean isRunning(){
        return isRunning.get();
    }

    private void iterate() {
        log.info("Iteration started");
        StopWatch2 stopWatch = new StopWatch2();

        Executor threadPoolExecutor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        CountDownLatch latch = new CountDownLatch(instruments.size());
        for (Instrument instrument : instruments) {
            threadPoolExecutor.execute(() -> {
                try {
                    processInstrument(instrument);
                } catch (Exception e) {
                    log.error(String.format("Exception during process instrument %s", instrument.getDatabankInstrument()), e);
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            if (!latch.await(100, TimeUnit.SECONDS)) { // 100 sec
                log.error("Engine iteration takes too long to be performed (>100 seconds)!");
            }
        } catch (InterruptedException e) {
            log.error("Engine iteration interrupted for some reason", e);
        }

        long iterationMillis = stopWatch.stop();
        healthMonitor.getCurrentEngineIterationTime().set(iterationMillis);
        healthMonitor.getMaxEngineIterationTime().getAndAccumulate(iterationMillis, Math::max);

        checkIlliquidInstruments();

        log.info("Iteration finished in {}", iterationMillis);
    }

    private void processInstrument(Instrument instrument) {
        SwapPosition activeSwapPosition = getActivePosition(instrument);
        if (!illiquidInsruments.containsKey(instrument.getDatabankInstrument()) || activeSwapPosition != null) {
            long activePositionEntryTime = activeSwapPosition != null ? activeSwapPosition.getCreatedDate().getTime() : 0L;
            PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument, activePositionEntryTime);

            if (activeSwapPosition != null) {
                if (binarbExecutionManager.checkClosePosition(activeSwapPosition, priceRecord)) {
                    log.info(String.format("got close condition for %s", instrument.getDatabankInstrument()));
                    binarbExecutionManager.closePosition(activeSwapPosition, priceRecord);
                }
            } else {
                if (binarbExecutionManager.checkEntryPosition(priceRecord)) {
                    log.info(String.format("got signal on %s", instrument.getDatabankInstrument()));
                    SwapPosition newPosition = binarbExecutionManager.openPosition(instrument, priceRecord);
                    activePositions.put(instrument.getDatabankInstrument(), newPosition.getId());
                }
            }
            priceRecorder.save(instrument.getDatabankInstrument(), priceRecord);
        }
    }

    private void checkIlliquidInstruments() {
        for (Map.Entry<String, Long> entry : illiquidInsruments.entrySet()) {
            if ((System.currentTimeMillis() - entry.getValue()) / 60 / 1000 >= ILLIQUID_STOP_MINUTES) {
                illiquidInsruments.remove(entry.getKey());
            }
        }
        for (Instrument instrument : instruments) {
            String databankInstrument = instrument.getDatabankInstrument();
            if (!illiquidInsruments.containsKey(databankInstrument)) {
                double diff = healthMonitor.getCurrentDiffPercent().getOrDefault(databankInstrument, Double.POSITIVE_INFINITY);
                if (diff < ILLIQUID_DIFF) {
                    log.info("Instrument {} put to illiquid. Current diff {}", databankInstrument, diff);
                    illiquidInsruments.put(databankInstrument, System.currentTimeMillis());
                }
            }
        }

    }

    private SwapPosition getActivePosition(Instrument instrument) {
        String databankInstrument = instrument.getDatabankInstrument();
        String positionId = activePositions.get(databankInstrument);
        if (positionId == null) {
            return null;
        }
        SwapPosition swapPosition = swapPositionRepository.getById(positionId);

        if (StringUtils.isEmpty(swapPosition.getExitTransactionId())) {
            Optional<SwapTransaction> entryTransaction = transactionRepository.findById(swapPosition.getEntryTransactionId());
            if (entryTransaction.isPresent() && entryTransaction.get().getStatus().isError()) {
                // Entry failed. It may have fail entry at need price or something else. Removing a position from active
                activePositions.remove(databankInstrument);
                return null;
            } else {
                return swapPosition;
            }
        } else {
            Optional<SwapTransaction> exitTransactionOptional = transactionRepository.findById(swapPosition.getExitTransactionId());
            if (exitTransactionOptional.isPresent()) {
                SwapTransaction exitTransaction = exitTransactionOptional.get();
                if (exitTransaction.getStatus().isAccomplished()) {
                    activePositions.remove(databankInstrument);
                    return null;
                } else {
                    return swapPosition;
                }
            } else { // unlikely it's possible scenario, but let's log
                log.error("Unable to find exit transaction with id {} in database for active position of {}", swapPosition.getExitTransactionId(), databankInstrument);
                activePositions.remove(databankInstrument);
                return null;
            }
        }
    }
}
