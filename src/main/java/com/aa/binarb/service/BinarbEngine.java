package com.aa.binarb.service;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.StrategiesFactory;
import com.aa.binarb.service.swap.strategies.BinarbStrategy;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbEngine {
    private final InstrumentService instrumentService;
    private final SwapPositionRepository swapPositionRepository;
    private final PriceRecordSupplier priceRecordSupplier;
    private final HealthMonitor healthMonitor;
    private final ApplicationContext context;
    private final Environment environment;
    private Map<StrategyType, BinarbStrategy> binarbStrategies;

    @AllArgsConstructor
    private static class ActivePositionInfo{
        private String positionId;
        private Long entryBlockNumber;
    }

    private final Map<String, ActivePositionInfo> activePositions = new ConcurrentHashMap<>(); // string pair -> SwapPosition
    private final Map<String, List<SwapPosition>> errorPositions = new ConcurrentHashMap<>();

    @ReloadableValue("${binarb.trading.maxSimultaneousTransactionsPerCoreCurrency}")
    private Integer MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY;

    @ReloadableValue("${binarb.trading.maxPositionsInSameBlock}")
    private Integer MAX_POSITIONS_IN_SAME_BLOCK;

    @ReloadableValue("${binarb.max.error.positions}")
    private int MAX_ERROR_POSITIONS_BY_INSTR;

    @ReloadableValue("${binarb.max.error.window.minutes}")
    private int MAX_ERROR_WINDOW_MINUTES;

    @PostConstruct
    private void init() {
        this.binarbStrategies = new HashMap<>();
        List<StrategyType> strategyTypes = StrategyType.getStrategyTypes(environment);
        for (StrategyType strategyType : strategyTypes) {
            binarbStrategies.put(strategyType, StrategiesFactory.getStrategy(context, strategyType));
        }
        List<Instrument> instruments = instrumentService.getInstruments();
        Set<String> pairs = instruments.stream().map(Instrument::getPair).collect(Collectors.toSet());

        List<SwapPosition> activePositionsList = swapPositionRepository.getActivePositions();

        for (SwapPosition swapPosition : activePositionsList) {
            if ( pairs.contains(swapPosition.getInstrument())) {
                log.info("Active position {} with id {} has been restored on starting", swapPosition.getInstrument(), swapPosition.getId());
                activePositions.put(swapPosition.getInstrument(), new ActivePositionInfo(swapPosition.getId(), swapPosition.getEntryPriceRecord().getPrimaryDexOfferRT().getLatestChangeBlockNumber()));
            }
        }
    }

    public void start() {
        List<Instrument> instruments = instrumentService.getInstruments();
        EngineStatus status = getStatus();
        if (status != EngineStatus.STOPPED) {
            throw new UnsupportedOperationException(String.format("Engine isn't stopped. Status: '%s'", status));
        }
        priceRecordSupplier.addFeedListener((instrument, priceRecord) -> processInstrument(instrument, priceRecord));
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

    private void processInstrument(Instrument instrument, PriceRecord priceRecord) {
        SwapPosition activeSwapPosition = getActivePosition(instrument.getPair());
        if (activeSwapPosition != null) {
            BinarbStrategy binarbStrategy = binarbStrategies.get(activeSwapPosition.getStrategyType());
            if (binarbStrategy.checkClosePosition(activeSwapPosition, priceRecord)) {
                log.info("got close condition for {}", instrument.getPair());
                binarbStrategy.closePosition(activeSwapPosition, priceRecord, instrument);
            }
        } else {
            CheckEntryPositionResponse bestEntryPositionResponse = null;
            StrategyType bestStrategy = null;
            for (BinarbStrategy binarbStrategy : binarbStrategies.values()) {
                if (binarbStrategy.isAllowPair(instrument.getPair())) {
                    CheckEntryPositionResponse checkEntryPositionResponse = binarbStrategy.checkEntryPosition(priceRecord, instrument);
                    if (isResponseBetter(bestEntryPositionResponse, checkEntryPositionResponse)) {
                        bestEntryPositionResponse = checkEntryPositionResponse;
                        bestStrategy = binarbStrategy.getStrategyType();
                    }
                }
            }
            if (bestEntryPositionResponse != null) {
                healthMonitor.getCurrentDiffPercent().put(instrument.getPair(), bestEntryPositionResponse.getExpectedGrossPnlPercent());
                if (bestEntryPositionResponse.isResponse()) {
                    int errorsForInstr = getErrorPositionsByInstr(instrument.getPair());
                    if (errorsForInstr < MAX_ERROR_POSITIONS_BY_INSTR) {
                        log.info(String.format("got signal on %s", instrument.getPair()));

                        synchronized (activePositions) {
                            if (checkMaxSimultaneousTransactionsPerCoreCurrency(instrument)
                                    && checkNoBaseCurrencyInSameBlock(instrument, priceRecord)
                                    && checkMaxPositionsInSameBlock(priceRecord)) {
                                SwapPosition newPosition = binarbStrategies.get(bestStrategy).openPosition(instrument, priceRecord, bestEntryPositionResponse);
                                activePositions.put(instrument.getPair(), new ActivePositionInfo(newPosition.getId(), priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber()));
                            }
                        }
                    } else {
                        log.info("Skip trade because current error positions is {}", errorsForInstr);
                    }
                }
            }
        }
        healthMonitor.getLastPrices().put(instrument.getPair(), priceRecord);
    }

    private SwapPosition getActivePosition(String pair) {
        if (activePositions.get(pair) != null && activePositions.get(pair).positionId != null) {
            String positionId = activePositions.get(pair).positionId;
                handleActivePositions(pair, positionId);
                return swapPositionRepository.findById(positionId).orElse(null);
        } else {
            return null;
        }
    }

    private void handleActivePositions(String pair, String positionId) {
        Optional<SwapPosition> swapPositionOptional = swapPositionRepository.findById(positionId);
        if (swapPositionOptional.isEmpty()) {
            // if position was deleted (by admin) from db
            if (activePositions.containsKey(pair)) {
                removeActivePosition(pair);
            }
        } else {
            SwapPosition swapPosition = swapPositionOptional.get();

            if (!isActivePosition(swapPosition)) {
                removeActivePosition(pair);

                errorPositions.putIfAbsent(pair, new ArrayList<>());
                errorPositions.get(pair).add(swapPosition);
            } else if (swapPosition.getPositionStatus() == PositionStatus.FINISHED) {
                removeActivePosition(pair);
            }
        }
    }

    private boolean isResponseBetter(CheckEntryPositionResponse bestResponse, CheckEntryPositionResponse currentResponse) {
        // currentResponse will be better:
        // if bestResponse is null
        // or if currentResponse have greater Usd Pnl
        // or if bestResponse is not response, but current is response (not response - it means skip signal)
        // or if bestResponse have PnlPercent is zero, but current is not (for showing pnlPercent in UI)

        if (bestResponse == null) {
            return true;
        } else if (currentResponse.getProjectedGrossPnlUsd() > bestResponse.getProjectedGrossPnlUsd()) {
            return true;
        } else if (currentResponse.isResponse() && !bestResponse.isResponse()) {
            return true;
        } else return bestResponse.getExpectedGrossPnlPercent() == 0 && currentResponse.getExpectedGrossPnlPercent() != 0;
    }

    private boolean isActivePosition(SwapPosition swapPosition) {
        PositionStatus positionStatus = swapPosition.getPositionStatus();
        BinanceExchangeStatus binanceExchangeStatus = swapPosition.getBinanceExchangeStatus();

        boolean commonActivePosition = !PositionStatus.INACTIVE_STATUSES.contains(positionStatus);

        boolean binanceActivePosition = !BinanceExchangeStatus.INACTIVE_STATUSES.contains(binanceExchangeStatus);

        return commonActivePosition || binanceActivePosition;
    }

    private void removeActivePosition(String pair) {
        synchronized (activePositions) {
            activePositions.remove(pair);
        }
    }

    private int getErrorPositionsByInstr(String pair) {
        List<SwapPosition> positions = errorPositions.get(pair);
        if (!CollectionUtils.isEmpty(positions)) {
            long maxErrorWindowTime = System.currentTimeMillis() - MAX_ERROR_WINDOW_MINUTES * 60L * 1000L;
            positions.removeIf(swapPosition -> swapPosition.getCreatedDate().getTime() < maxErrorWindowTime);
            return positions.size();
        } else {
            return 0;
        }
    }

    private boolean checkNoBaseCurrencyInSameBlock(Instrument instrument, PriceRecord priceRecord) {
        for (Map.Entry<String, ActivePositionInfo> entry : activePositions.entrySet()) {
            String pair = entry.getKey();
            ActivePositionInfo activePositionInfo = entry.getValue();

            boolean matchingBaseCurrencies = InstrumentUtil.getBaseCurrency(pair).equals(instrument.getBaseCurrency());
            if (matchingBaseCurrencies) {
                boolean matchingBlocks = priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber() != null &&
                        priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber().equals(activePositionInfo.entryBlockNumber);
                if (matchingBlocks) {
                    log.info("There is same base coin active position {} opened within same block {}", pair, priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber());
                    return false;
                }
            }
        }
        return true;
    }

    private boolean checkMaxPositionsInSameBlock(PriceRecord priceRecord) {
        if (MAX_POSITIONS_IN_SAME_BLOCK != null) {
            Long priceBlock = priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber();
            int positions = 0;
            for (Map.Entry<String, ActivePositionInfo> entry : activePositions.entrySet()) {
                ActivePositionInfo activePositionInfo = entry.getValue();
                if (priceBlock.equals(activePositionInfo.entryBlockNumber)) {
                    positions++;
                }
            }
            if  (positions < MAX_POSITIONS_IN_SAME_BLOCK) {
                return true;
            } else {
                log.info("There are already {} simultaneous positions in current block", positions);
                return false;
            }
        } else {
            return true;
        }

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
        for (String pair : activePositions.keySet()) {
            if (quoteCurrency.equals(InstrumentUtil.getQuoteCurrency(pair))) {
                ++amount;
            }
        }
        return amount;
    }
}
