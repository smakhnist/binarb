package com.aa.binarb.service.swap.strategies;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Exchange;
import com.aa.binarb.domain.transaction.handler.ChangeBinanceExchangeStatusTransactionHandler;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.instruments.instrumentsFilter.BinanceMarginTradingInstrumentFilter;
import com.aa.binarb.service.swap.BinanceLongShortOrdersManager;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.PositionPnlCalculatorUtil;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.service.swap.TargetProfitSpreadResponse;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.OrderSide;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

@Service
@Slf4j
public class BinanceLongStrategy extends AbstractBinarbStrategy {
    private final BinanceLongShortOrdersManager binanceLongShortOrdersManager;

    @ReloadableValue("${binarb.trading.max.holding.seconds}")
    private Integer MAX_HOLDING_SECONDS;

    @ReloadableValue("${binarb.binance.trading.multiplier}")
    private Double TRADING_MULTIPLIER;

    @ReloadableValue("${binarb.binance.trading.trailing.stop.percent}")
    private Double TRAILING_STOP_PERCENT;

    private final Map<String, Double> trailingPriceMap = new HashMap<>();

    public BinanceLongStrategy(SwapPositionRepository swapPositionRepository,
                               SwapTransactionRepository swapTransactionRepository,
                               BlockchainSwapService blockchainSwapService,
                               QuoteCurrencyHelper quoteCurrencyHelper,
                               HealthMonitor healthMonitor,
                               DexRTMultidexService dexRTMultidexService,
                               BinanceMarginTradingInstrumentFilter binanceMarginTradingInstrumentFilter,
                               AuditService auditService,
                               DexRTService dexRTService,
                               BinanceLongShortOrdersManager binanceLongShortOrdersManager) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, binanceMarginTradingInstrumentFilter, auditService, dexRTService, StrategyType.BINANCE_LONG);
        this.binanceLongShortOrdersManager = binanceLongShortOrdersManager;
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        if (priceRecord.getPrimaryDexOfferRT() == null ||
                CollectionUtils.isEmpty(priceRecord.getPrimaryDexOfferRT().getBidLevels()) ||
                priceRecord.getBenchmarkQuotes() == null) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        PriceQuote benchmarkQuote = priceRecord.getBenchmarkQuotes().get(Exchange.BINANCE);
        DexOfferRT dexOfferRT = priceRecord.getPrimaryDexOfferRT();
        TargetProfitSpreadResponse targetProfit = getTargetProfitSpread(dexOfferRT.getBidLevels(), benchmarkQuote, instrument);

        if (targetProfit == null) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        if (priceRecord.getIsPrimaryUpdate()) {
            return CheckEntryPositionResponse.noEntry(targetProfit.getTargetProfitPercent());
        }

        // check whether potential profit is bigger than MIN_DESIRED_PROFIT_PERCENT
        if (targetProfit.getTargetProfitPercent() >= MIN_DESIRED_PROFIT_PERCENT + MIN_ENTRY_SLIPPAGE_PERCENT) {
            log.info("targetProfitPercent={} for {}. Initiating an entry trade", targetProfit.getTargetProfitPercent(), instrument.getPair());

            double multiplier = targetProfit.getBestLevel().getAmount() / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();

            return CheckEntryPositionResponse.builder()
                    .response(true)
                    .projectedGrossPnlUsd(targetProfit.getBestLevelUsdPnL())
                    .bestDexEntryLevel(targetProfit.getBestLevel())
                    .benchmarkExchange(Exchange.BINANCE)
                    .expectedGrossPnlPercent(targetProfit.getTargetProfitPercent())
                    .inOutSpreadPercent(targetProfit.getInOutSpreadPercent())
                    .entryDexes(targetProfit.getEntryDexes())
                    .multiplier(multiplier)
                    .multidex(targetProfit.isMultidex())
                    .diffBetweenStraigtAndMultidex(targetProfit.getDiffBetweenStraightAndMultidex())
                    .build();
        } else {
            return CheckEntryPositionResponse.noEntry(targetProfit.getTargetProfitPercent());
        }
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        long positionSeconds = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000;
        if (position.getBinanceExchangeStatus() == BinanceExchangeStatus.OPEN_DONE && positionSeconds >= MAX_HOLDING_SECONDS) {
            return true;
        }

        double trailingStopPrice = trailingPriceMap.get(position.getInstrument());
        double askPrice = priceRecord.getBenchmarkQuotes().get(Exchange.BINANCE).getAsk();
        double pct = 100 * (trailingStopPrice - askPrice) / trailingStopPrice;
        if (pct >= TRAILING_STOP_PERCENT) {
            return true;
        } else {
            trailingPriceMap.put(position.getInstrument(), Math.max(trailingStopPrice, askPrice));
            return false;
        }
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {

        Double sizeMultiplier = checkEntryPositionResponse.getMultiplier();
        double tradeSize = checkEntryPositionResponse.getBestDexEntryLevel().getAmount() * TRADING_MULTIPLIER;

        SwapPosition swapPosition = new SwapPosition();
        swapPosition.setCreatedDate(NtpDateProvider.getAsDate());
        swapPosition.setEntryPriceRecord(entryPriceRecord);
        swapPosition.setInstrumentId(instrument.getId());
        swapPosition.setInstrument(instrument.getPair());
        swapPosition.setSize(tradeSize);
        swapPosition.setSetupMultiplier(sizeMultiplier);
        swapPosition.setStatusChangeListener(new BinanceShortPositionStatusChangeListener());
        swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.OPEN_INIT);
        swapPosition.setEntryDiffBetweenStraigtAndMultidex(checkEntryPositionResponse.getDiffBetweenStraigtAndMultidex());
        swapPosition.setEntryDexes(checkEntryPositionResponse.getEntryDexes());
        swapPosition.setStrategyType(StrategyType.BINANCE_LONG);
        swapPosition.setBenchmarkExchange(checkEntryPositionResponse.getBenchmarkExchange());

        swapPosition.setEntryDiffPercent(checkEntryPositionResponse.getExpectedGrossPnlPercent());

        swapPosition.setEntryInOutSpreadPercent(checkEntryPositionResponse.getInOutSpreadPercent());

        swapPosition.setMinDesiredProfitPercent(MIN_DESIRED_PROFIT_PERCENT);


        swapPositionRepository.save(swapPosition);
        log.info("Open position for {} with size: {}", instrument.getPair(), tradeSize);

        SwapTransaction swapTransaction = binanceLongShortOrdersManager.openPosition(swapPosition,
                entryPriceRecord.getBenchmarkQuotes().get(Exchange.BINANCE).getAsk(), instrument,
                tradeSize, OrderSide.BUY,
                new ChangeBinanceExchangeStatusTransactionHandler(BinanceExchangeStatus.OPEN_DONE, BinanceExchangeStatus.OPEN_FAILED));

        trailingPriceMap.put(instrument.getPair(), swapTransaction.getExecutionPrice());

        return swapPosition;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        if (position.getBinanceExchangeStatus() != BinanceExchangeStatus.OPEN_DONE &&
                position.getBinanceExchangeStatus() != BinanceExchangeStatus.CLOSE_FAILED) {
            throw new IllegalStateException("You're trying to close position for which did not open margin order");
        }

        position.setBinanceExchangeStatus(BinanceExchangeStatus.CLOSE_INIT);
        swapPositionRepository.save(position);
        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());

        binanceLongShortOrdersManager.closePosition(position, exitPriceRecord.getBenchmarkQuotes().get(Exchange.BINANCE).getBid(), instrument.getPair(), entryTransaction.getActualAmountOut(),  OrderSide.SELL,
                new ChangeBinanceExchangeStatusTransactionHandler(BinanceExchangeStatus.CLOSE_DONE, BinanceExchangeStatus.CLOSE_FAILED));
    }
    private TargetProfitSpreadResponse getTargetProfitSpread(Map<Double, DexOfferLevel> offerLevels,
                                                             PriceQuote benchmarkQuote, Instrument instrument) {
        DexOfferLevel bestLevel = null;
        double bestLevelPnl = -Double.MAX_VALUE; // yes, not Double.MIN_VALUE
        double bestMultiplier = 0;
        for (Map.Entry<Double, DexOfferLevel> entryLevel : offerLevels.entrySet()){
            DexOfferLevel level = entryLevel.getValue();
            double val = benchmarkQuote.getAsk() * (level.getAmount() - benchmarkQuote.getAsk());
            if (val > bestLevelPnl){
                bestLevelPnl = val;
                bestLevel = level;
                bestMultiplier = bestLevel.getAmount() / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
            }
        }

        if (bestLevel != null) {
            if (bestMultiplier == CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL) {
                log.info("Skip the trade because control multiplier has the best pnl");
                return null;
            }
            double targetProfitPercent = 100.0 * (bestLevel.getPrice() - benchmarkQuote.getAsk()) / bestLevel.getPrice();
            double bestLevelUsdPnl = bestLevel.getAmount() * getQuoteCurrencyPriceUsd(instrument) * targetProfitPercent / 100.0;

            List<String> dexes = bestLevel.getPath().stream().map(dexPathItem -> dexPathItem.getDexPair().getDex().name()).collect(Collectors.toList());

            return new TargetProfitSpreadResponse(targetProfitPercent, 0.0, bestLevel, bestMultiplier, bestLevelUsdPnl, false, 0.0, dexes);
        }
        return null;
    }

    private static class BinanceShortPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 466769830124356500L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            BinanceExchangeStatus exchangeStatus = swapPosition.getBinanceExchangeStatus();
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            if (exchangeStatus == BinanceExchangeStatus.OPEN_DONE) {
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
            }

            if (exchangeStatus == BinanceExchangeStatus.CLOSE_DONE) {
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
                swapPosition.setTotalEntryFeeUsd(swapPosition.getTotalEntryFeeUsd() + entryTransaction.getSwapCoreInfo().getFeeUsd());
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
