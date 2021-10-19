package com.aa.binarb.service;


import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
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
import com.aa.binarb.service.dex.DEXPriceService;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.BinarbExecutionManager;
import com.aa.binarb.service.util.InstrumentUtil;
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
    private final DEXPriceService dexPriceService;

    @ReloadableValue("${binarb.engine.thread.pool.size}")
    private Integer THREAD_POOL_SIZE;

    @ReloadableValue("${binarb.engine.illiquid.diff}")
    private Integer ILLIQUID_DIFF;

    @ReloadableValue("${binarb.engine.illiquid.stop.minutes}")
    private Integer ILLIQUID_STOP_MINUTES;

    private Map<String, String> activePositions;
    private List<Instrument> instruments;

    private ExecutorService threadPoolExecutor;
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
        new Thread(() -> {
            while (isRunning.get()) {
                iterate();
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
            if (threadPoolExecutor != null && !threadPoolExecutor.isTerminated()){
                return EngineStatus.STOP_PENDING;
            } else {
                return EngineStatus.STOPPED;
            }
        }
    }

    private void iterate() {
        log.info("Iteration started");
        StopWatch2 stopWatch = new StopWatch2();

        threadPoolExecutor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        CountDownLatch latch = new CountDownLatch(instruments.size());
        for (Instrument instrument : instruments) {
            SwapPosition activeSwapPosition = getActivePosition(instrument.getPair());
            if (!healthMonitor.getIlliquidInstruments().containsKey(instrument.getPair()) ||
                    activeSwapPosition != null) { // omit any illiquid instrument but not the case when there is an active position in progress
                threadPoolExecutor.execute(() -> {
                    try {
                        processInstrument(instrument);
                    } catch (Exception e) {
                        log.error(String.format("Exception during process instrument %s", instrument.getPair()), e);
                    } finally {
                        latch.countDown();
                    }
                });
            } else {
                latch.countDown();
            }
        }

        try {
            if (!latch.await(100, TimeUnit.SECONDS)) { // 100 sec
                log.error("Engine iteration takes too long to be performed (>100 seconds)!");
            }
        } catch (InterruptedException e) {
            log.error("Engine iteration interrupted for some reason", e);
        } finally {
            threadPoolExecutor.shutdown();
        }

        long iterationMillis = stopWatch.stop();
        healthMonitor.getCurrentEngineIterationTime().set(iterationMillis);
        healthMonitor.getMaxEngineIterationTime().getAndAccumulate(iterationMillis, Math::max);
        healthMonitor.getAvgEngineIterationTime().addAngGet(iterationMillis);

        checkIlliquidInstruments();

        log.info("Iteration finished in {}", iterationMillis);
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
            if (binarbExecutionManager.checkEntryPosition(priceRecord)) {
                priceRecordSupplier.adjustOnEntrySignal(priceRecord, instrument);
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

        for (Iterator<Map.Entry<String, Long>> iterator = illiquidInstruments.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<String, Long> entry = iterator.next();
            String pair = entry.getKey();
            Long timeMarkedIlliquid = entry.getValue();
            if ((System.currentTimeMillis() - timeMarkedIlliquid) / 60 / 1000 >= ILLIQUID_STOP_MINUTES){
                healthMonitor.getCurrentDiffPercent().remove(pair);
                iterator.remove();
            }
        }

        for (Instrument instrument : instruments) {
            String pair = instrument.getPair();
            if (!illiquidInstruments.containsKey(pair)) {
                double diff = healthMonitor.getCurrentDiffPercent().getOrDefault(pair, Double.POSITIVE_INFINITY);
                if (ILLIQUID_DIFF != null && diff < ILLIQUID_DIFF) {
                    log.info("Instrument {} put to illiquid. Current diff {}", pair, diff);
                    illiquidInstruments.putIfAbsent(pair, System.currentTimeMillis());
                    dexPriceService.removeCacheItem(instrument.getPrimaryDexTokenId(), InstrumentUtil.getCoinFromPair(pair));
                }
            }
        }
    }

    private SwapPosition getActivePosition(String pair) {
        String positionId = activePositions.get(pair);
        if (positionId == null) {
            return null;
        }
        SwapPosition swapPosition = swapPositionRepository.getById(positionId);

        if (StringUtils.isEmpty(swapPosition.getExitTransactionId())) {
            //  Temporarily commented. After the tests, will need to uncomment.
            /*
            Optional<SwapTransaction> entryTransaction = transactionRepository.findById(swapPosition.getEntryTransactionId());
            if (entryTransaction.isPresent() && entryTransaction.get().getStatus().isError()) {
                // Entry failed. It may have fail entry at need price or something else. Removing a position from active
                activePositions.remove(pair);
                return null;
            } else {
                return swapPosition;
            }
            */
            return swapPosition;
        } else {
            Optional<SwapTransaction> exitTransactionOptional = transactionRepository.findById(swapPosition.getExitTransactionId());
            if (exitTransactionOptional.isPresent()) {
                SwapTransaction exitTransaction = exitTransactionOptional.get();
                if (exitTransaction.getStatus().isAccomplished()) {
                    activePositions.remove(pair);
                    return null;
                } else {
                    return swapPosition;
                }
            } else { // unlikely it's possible scenario, but let's log
                log.error("Unable to find exit transaction with id {} in database for active position of {}", swapPosition.getExitTransactionId(), pair);
                activePositions.remove(pair);
                return null;
            }
        }
    }
}
