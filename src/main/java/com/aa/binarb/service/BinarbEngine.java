package com.aa.binarb.service;


import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.service.instruments.InstrumentsFilter;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.BinarbExecutionManager;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbEngine {
    private final InstrumentService instrumentService;
    private final BinarbExecutionManager binarbExecutionManager;
    private final SwapPositionRepository swapPositionRepository;
    private final SwapPositionCustomRepository swapPositionCustomRepository;
    private final PriceRecorder priceRecorder;
    private final PriceRecordSupplier priceRecordSupplier;
    private final PnlAndSpreadCalculator pnlAndSpreadCalculator;
    private final HealthMonitor healthMonitor;
    private final InstrumentsFilter instrumentsFilter;

    @AllArgsConstructor
    private static class ActivePositionInfo{
        private String positionId;
        private Long entryBlockNumber;
    }

    private final Map<InstrumentKey, ActivePositionInfo> activePositions = new ConcurrentHashMap<>(); // instrument.key -> SwapPosition
    private final Map<InstrumentKey, List<SwapPosition>> errorPositions = new ConcurrentHashMap<>();

    @ReloadableValue("${binarb.trading.maxSimultaneousTransactionsPerCoreCurrency}")
    private Integer MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY;

    @ReloadableValue("${binarb.max.error.positions}")
    private int MAX_ERROR_POSITIONS_BY_INSTR;

    @ReloadableValue("${binarb.max.error.window.minutes}")
    private int MAX_ERROR_WINDOW_MINUTES;

    @PostConstruct
    private void init() {
        List<Instrument> instruments = instrumentService.getInstruments();
        List<String> filteredOut = new ArrayList<>();
        for (Iterator<Instrument> iterator = instruments.iterator(); iterator.hasNext(); ) {
            Instrument i = iterator.next();
            if (!instrumentsFilter.isAllowInstrument(i)) {
                filteredOut.add(i.getPair());
                iterator.remove();
            }
        }
        if (!filteredOut.isEmpty()) {
            log.info("following pairs will be excluded by instrumentsFilter {}", filteredOut);
        }

        Set<InstrumentKey> supportedPairs = instruments.stream().map(Instrument::getKey).collect(Collectors.toSet());

        List<SwapPosition> activePositionsList = swapPositionCustomRepository.getActivePositions();

        for (SwapPosition swapPosition : activePositionsList) {
            InstrumentKey instrumentKey = new InstrumentKey(swapPosition.getInstrument(), swapPosition.getDexInfo());
            if (supportedPairs.contains(instrumentKey)) {
                log.info("Active position {} with id {} has been restored on starting", swapPosition.getInstrument(), swapPosition.getId());
                activePositions.put(instrumentKey, new ActivePositionInfo(swapPosition.getId(), swapPosition.getEntryPriceRecord().getPrimaryDexLatestChangeBlockNumber()));
            }
        }
    }

    public void start() {
        List<Instrument> instruments = instrumentService.getInstruments();
        EngineStatus status = getStatus();
        if (status != EngineStatus.STOPPED) {
            throw new UnsupportedOperationException(String.format("Engine isn't stopped. Status: '%s'", status));
        }
        priceRecordSupplier.addFeedListener((instrument, priceRecord, multiplier) -> processInstrument(instrument, priceRecord, multiplier));
        priceRecordSupplier.start(instruments);
    }

    public void stop() {
        priceRecordSupplier.stop();
    }

    public EngineStatus getStatus() {
        if (priceRecordSupplier.isRunning()){
            return EngineStatus.RUNNING;
        } else {
            return EngineStatus.STOPPED;
        }
    }

    private void processInstrument(Instrument instrument, PriceRecord priceRecord, double sizeMultiplier) {
        SwapPosition activeSwapPosition = getActivePosition(instrument.getKey());

        if (activeSwapPosition != null) {
            if (Objects.equals(activeSwapPosition.getSetupMultiplier(), sizeMultiplier) && binarbExecutionManager.checkClosePosition(activeSwapPosition, priceRecord)) {
                log.info("got close condition for {}", instrument.getPair());
                binarbExecutionManager.closePosition(activeSwapPosition, priceRecord, instrument);
            }
        } else {
            if (binarbExecutionManager.checkEntryPosition(priceRecord, instrument, sizeMultiplier)) {
                int errorsForInstr = getErrorPositionsByInstr(instrument.getKey());
                if (errorsForInstr < MAX_ERROR_POSITIONS_BY_INSTR) {
                    log.info(String.format("got signal on %s", instrument.getPair()));

                    synchronized (activePositions) {
                        if (checkMaxSimultaneousTransactionsPerCoreCurrency(instrument)
                        && checkNoBaseCurrencyInSameBlock(instrument, priceRecord, sizeMultiplier)) {
                            SwapPosition newPosition = binarbExecutionManager.openPosition(instrument, priceRecord, sizeMultiplier);
                            activePositions.put(instrument.getKey(), new ActivePositionInfo(newPosition.getId(), priceRecord.getPrimaryDexLatestChangeBlockNumber()));
                            priceRecordSupplier.activateAllUpdatesMode(instrument.getPair());
                        }
                    }
                } else {
                    log.info("Skip trade because current error positions is {}", errorsForInstr);
                }
            }
        }
        priceRecorder.save(instrument.getKey(), priceRecord, sizeMultiplier);
        healthMonitor.getCurrentDiffPercent().put(instrument.getKey(), pnlAndSpreadCalculator.calculateAndGetDiffPercent(priceRecord));
    }

    private SwapPosition getActivePosition(InstrumentKey instrumentKey) {
        String positionId = activePositions.get(instrumentKey).positionId;
        if (positionId != null) {
            handleActivePositions(instrumentKey, positionId);
            return swapPositionRepository.findById(positionId).orElse(null);
        } else {
            return null;
        }
    }

    private void handleActivePositions(InstrumentKey instrumentKey, String positionId) {
        Optional<SwapPosition> swapPositionOptional = swapPositionRepository.findById(positionId);
        if (swapPositionOptional.isEmpty()) {
            // if position was deleted (by admin) from db
            if (activePositions.containsKey(instrumentKey)) {
                removeActivePosition(instrumentKey);
            }
        } else {
            SwapPosition swapPosition = swapPositionOptional.get();

            if (swapPosition.getPositionStatus() == PositionStatus.SWAP_ERROR) {
                removeActivePosition(instrumentKey);

                errorPositions.putIfAbsent(instrumentKey, new ArrayList<>());
                errorPositions.get(instrumentKey).add(swapPosition);
            } else if (swapPosition.getPositionStatus() == PositionStatus.FINISHED) {
                removeActivePosition(instrumentKey);
            }
        }
    }

    private void removeActivePosition(InstrumentKey instrumentKey) {
        synchronized (activePositions) {
            activePositions.remove(instrumentKey);
            boolean areAnyActivePositionsOfPair = activePositions.keySet().stream().anyMatch(x-> x.getPair().equalsIgnoreCase(instrumentKey.getPair()));
            if (!areAnyActivePositionsOfPair){
                priceRecordSupplier.deactivateAllUpdatesMode(instrumentKey.getPair());
            }
        }
    }

    private int getErrorPositionsByInstr(InstrumentKey instrumentKey) {
        List<SwapPosition> positions = errorPositions.get(instrumentKey);
        if (!CollectionUtils.isEmpty(positions)) {
            long maxErrorWindowTime = System.currentTimeMillis() - MAX_ERROR_WINDOW_MINUTES * 60L * 1000L;
            positions.removeIf(swapPosition -> swapPosition.getCreatedDate().getTime() < maxErrorWindowTime);
            return positions.size();
        } else {
            return 0;
        }
    }

    private boolean checkNoBaseCurrencyInSameBlock(Instrument instrument, PriceRecord priceRecord, double sizeMultiplier) {
        if (sizeMultiplier >= 1.0) { // for max multiplier we consider liquidity is enough to open positions within same block
            return true;
        }
        for (Map.Entry<InstrumentKey, ActivePositionInfo> entry : activePositions.entrySet()) {
            InstrumentKey activePosInstrumentKey = entry.getKey();
            ActivePositionInfo activePositionInfo = entry.getValue();

            boolean matchingDex = activePosInstrumentKey.getDex() == instrument.getPrimaryDexInfo();
            if (matchingDex) {
                boolean matchingBaseCurrencies = InstrumentUtil.getBaseCurrency(activePosInstrumentKey.getPair()).equals(instrument.getBaseCurrency());
                if (matchingBaseCurrencies) {
                    boolean matchingBlocks = priceRecord.getPrimaryDexLatestChangeBlockNumber() != null &&
                            priceRecord.getPrimaryDexLatestChangeBlockNumber().equals(activePositionInfo.entryBlockNumber);
                    if (matchingBlocks) {
                        log.info("There is same base coin active position {} opened within same block {}", activePosInstrumentKey, priceRecord.getPrimaryDexLatestChangeBlockNumber());
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private boolean checkMaxSimultaneousTransactionsPerCoreCurrency(Instrument instrument) {
        if (MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY != null) {
            String quoteCurrency = instrument.getQuoteCurrency();
            int progressPositionsAmountOfQuoteCurrency = getProgressPositionsAmountOfQuoteCurrency(quoteCurrency);
            if (progressPositionsAmountOfQuoteCurrency >= MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY) {
                log.info("There are already {} simultaneous positions in progress for quote currency {}", progressPositionsAmountOfQuoteCurrency, quoteCurrency);
                return false;
            }
        }
        return true;
    }

    private int getProgressPositionsAmountOfQuoteCurrency(String quoteCurrency) {
        int amount = 0;
        for (InstrumentKey instrumentKey : activePositions.keySet()) {
            if (quoteCurrency.equals(InstrumentUtil.getQuoteCurrency(instrumentKey.getPair()))) {
                ++amount;
            }
        }
        return amount;
    }
}
