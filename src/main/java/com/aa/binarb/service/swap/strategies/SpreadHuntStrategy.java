package com.aa.binarb.service.swap.strategies;


import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.aa.binarb.domain.Exchange;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.instruments.instrumentsFilter.DefaultInstrumentsFilter;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.PositionPnlCalculatorUtil;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.service.swap.TargetProfitSpreadResponse;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.dexrt.api.MultiDexResponseOffers;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

@Service
@Slf4j
public class SpreadHuntStrategy extends AbstractBinarbStrategy {

    private static final String EXIT_DIFF_PERCENTS_DEFAULT_KEY = "DEFAULT";

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    @ReloadableValue("${binarb.exit.diff.percent}")
    private Number EXIT_DIFF_PERCENT;

    @ReloadableValue("${binarb.trading.exit.slippage.percent}")
    private Double EXIT_SLIPPAGE_PERCENT; // slippage for exiting out of position

    @ReloadableValue("${binarb.trading.use.multidex.after.profit.percent}")
    protected double MULTIDEX_AFTER_PROFIT_PERCENT;

    @ReloadableValue("${binarb.transactions.swap.gas.price}")
    private Double SWAP_GAS_PRICE;

    @ReloadableValue("${binarb.transactions.swap.gas.price.dex.liquidity}")
    protected Double SWAP_GAS_PRICE_ON_DEX_LIQUIDITY;

    public SpreadHuntStrategy(SwapPositionRepository swapPositionRepository,
                              SwapTransactionRepository swapTransactionRepository,
                              BlockchainSwapService blockchainSwapService,
                              QuoteCurrencyHelper quoteCurrencyHelper,
                              HealthMonitor healthMonitor,
                              DexRTMultidexService dexRTMultidexService,
                              DefaultInstrumentsFilter defaultInstrumentsFilter,
                              AuditService auditService,
                              DexRTService dexRTService) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, defaultInstrumentsFilter, auditService, dexRTService, StrategyType.SPREAD_HUNT);
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {
        return super.openPosition(instrument, entryPriceRecord, checkEntryPositionResponse,
                new SpreadHuntPositionStatusChangeListener());
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {

        if (priceRecord.getPrimaryDexOfferRT() == null ||
                CollectionUtils.isEmpty(priceRecord.getPrimaryDexOfferRT().getBidLevels()) ||
                CollectionUtils.isEmpty(priceRecord.getPrimaryDexOfferRT().getAskLevels()) ||
                priceRecord.getBenchmarkQuotes() == null) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        PriceQuote benchmarkQuote = priceRecord.getBenchmarkQuotes().get(Exchange.BINANCE);
        DexOfferRT dexOfferRT = priceRecord.getPrimaryDexOfferRT();

        TargetProfitSpreadResponse targetProfit = getTargetProfitSpread(dexOfferRT.getAskLevels(),
                dexOfferRT.getBidLevels(),
                benchmarkQuote, instrument, false, null);

        if (targetProfit == null) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        if (targetProfit.getTargetProfitPercent() > MULTIDEX_AFTER_PROFIT_PERCENT) {
            MultiDexResponseOffers multiDexOfferLevels = dexRTMultidexService.getOffers(instrument, targetProfit.bestLevel.getAmount(), priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber());
            if (multiDexOfferLevels != null) {
                TargetProfitSpreadResponse multidexTargetProfit = getTargetProfitSpread(multiDexOfferLevels.getAskLevels(),
                        multiDexOfferLevels.getBidLevels(), benchmarkQuote, instrument, true, targetProfit.getTargetProfitPercent());
                if (multidexTargetProfit != null) {
                    if (multidexTargetProfit.getTargetProfitPercent() > targetProfit.getTargetProfitPercent()) {
                        targetProfit = multidexTargetProfit;
                    }
                }
            }
        }

        double multiplier = targetProfit.getBestLevel().getAmount() / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();

        // check whether potential profit is bigger than MIN_DESIRED_PROFIT_PERCENT
        if (targetProfit.getTargetProfitPercent() >= MIN_DESIRED_PROFIT_PERCENT + MIN_ENTRY_SLIPPAGE_PERCENT) {
            log.info("targetProfitPercentConsiderSpread={} for {}. Initiating an entry trade", targetProfit.getTargetProfitPercent(), instrument.getPair());

            // check expected return in USD
            if (MIN_DESIRED_USD_PNL != null) {
                if (targetProfit.getBestLevelUsdPnL() < MIN_DESIRED_USD_PNL) {
                    log.info("expectedUsdPnl for {} is {}. Skip entry", instrument.getPair(), targetProfit.getBestLevelUsdPnL());
                    return CheckEntryPositionResponse.noEntry(targetProfit.getTargetProfitPercent());
                }
            }


            // calculating acceptable slippage percent. we want at minimum MIN_DESIRED_PROFIT_PERCENT % in worst scenario.
            double acceptableSlippagePercent = targetProfit.getTargetProfitPercent() - MIN_DESIRED_PROFIT_PERCENT;
            // for spread_hunt we must roughly limit acceptableSlippagePercent to prevent dangerous negative spread outliers (when ask far below bid)
            // in order to reduce risks and considerably loss trades, let's limit by MIN_ENTRY_SLIPPAGE_PERCENT + MIN_DESIRED_PROFIT_PERCENT
            acceptableSlippagePercent = (targetProfit.getInOutSpreadPercent() >= 0.0) ? acceptableSlippagePercent : Math.min(acceptableSlippagePercent, MIN_ENTRY_SLIPPAGE_PERCENT + MIN_DESIRED_PROFIT_PERCENT);

            return CheckEntryPositionResponse.builder()
                    .response(true)
                    .projectedGrossPnlUsd(targetProfit.getBestLevelUsdPnL())
                    .bestDexEntryLevel(targetProfit.getBestLevel())
                    .expectedGrossPnlPercent(targetProfit.getTargetProfitPercent())
                    .inOutSpreadPercent(targetProfit.getInOutSpreadPercent())
                    .multiplier(multiplier)
                    .entryDexes(targetProfit.getEntryDexes())
                    .diffBetweenStraigtAndMultidex(targetProfit.getDiffBetweenStraightAndMultidex())
                    .multidex(targetProfit.isMultidex())
                    .gasPrice(priceRecord.getIsPrimaryUpdate() ? SWAP_GAS_PRICE_ON_DEX_LIQUIDITY : SWAP_GAS_PRICE)
                    .slippage(acceptableSlippagePercent)
                    .build();
        } else {
            return CheckEntryPositionResponse.noEntry(targetProfit.getTargetProfitPercent());
        }
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        if (priceRecord == null || priceRecord.getBenchmarkQuotes() == null ||
                priceRecord.getPrimaryDexOfferRT() == null || priceRecord.getPrimaryDexOfferRT().getBidLevels() == null) {
            return false;
        }
        double tradeSize = position.getSize();
        DexOfferLevel dexOfferLevel = priceRecord.getPrimaryDexOfferRT().getBidLevels().get(tradeSize);
        double diffPercent = 100.0 * (priceRecord.getBenchmarkQuotes().get(Exchange.BINANCE).getBid() - dexOfferLevel.getPrice()) / priceRecord.getBenchmarkQuotes().get(Exchange.BINANCE).getBid();

        if (position.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
            if (diffPercent < EXIT_DIFF_PERCENT.doubleValue()) {
                return true;
            } else {
                long positionMinutes = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000 / 60;
                return positionMinutes >= MAX_HOLDING_MINUTES;
            }
        } else {
            return false;
        }
    }

    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        if (position.getExitTransactionId() != null) {
            throw new IllegalStateException("You're trying to close position for which exit transaction has been started");
        }

        position.setPositionStatus(PositionStatus.REVERSE_SWAP_INITIALIZED);
        position.setExitPriceRecord(exitPriceRecord);
        position.setExitSlippagePercent(EXIT_SLIPPAGE_PERCENT);
        swapPositionRepository.save(position);

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());

        double exitAmountIn = entryTransaction.getActualAmountOut();

        DexOfferLevel exitLevel = exitPriceRecord.getPrimaryDexOfferRT().getBidLevels().get(position.getSize());
        double bidPriceExitFloor = exitLevel.getPrice();

        // check price multidex
        MultiDexResponseOffers multiDexOfferLevels = dexRTMultidexService.getOffers(instrument, exitAmountIn, exitPriceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber());
        if (multiDexOfferLevels != null && multiDexOfferLevels.getBidLevels().get(exitAmountIn) != null) {
            DexOfferLevel multiDexOfferLevel = multiDexOfferLevels.getBidLevels().get(exitAmountIn);
            if (multiDexOfferLevel.getPrice() > bidPriceExitFloor) {
                exitLevel = multiDexOfferLevel;
            }
        }

        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPriceExitFloor, false, EXIT_SLIPPAGE_PERCENT);
        SwapTransaction exitTransaction = blockchainSwapService.swap(position.getId(),
                position.getTokenTo(),
                position.getInstrument(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor,
                exitLevel, SWAP_GAS_PRICE, TransactionType.EXIT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }

    private TargetProfitSpreadResponse getTargetProfitSpread(Map<Double, DexOfferLevel> askLevels,
                                                             Map<Double, DexOfferLevel> bidLevels,
                                                             PriceQuote benchmarkQuote, Instrument instrument,
                                                             boolean multidex, Double straightTargetProfitPercent) {
        DexOfferLevel bestAskLevel = null;
        DexOfferLevel bestBidLevel = null;
        double bestLevelPnl = -Double.MAX_VALUE; // yes, not Double.MIN_VALUE
        double bestMultiplier = 0;
        for (Map.Entry<Double, DexOfferLevel> entryLevel :askLevels.entrySet()){
            double amount = entryLevel.getKey();
            DexOfferLevel askLevel = entryLevel.getValue();
            DexOfferLevel bidLevel = bidLevels.get(amount);
            double levelSpread = askLevel.getPrice() - bidLevel.getPrice();
            double val = askLevel.getAmount() * (benchmarkQuote.getBid() - askLevel.getPrice() - levelSpread);
            if (val > bestLevelPnl){
                bestLevelPnl = val;
                bestAskLevel = askLevel;
                bestBidLevel = bidLevel;
                bestMultiplier = amount / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
            }
        }

        if (bestAskLevel != null) {
            if (bestMultiplier == CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL) {
                log.info("Skip the trade because control multiplier has the best pnl");
                return null;
            }
            // skip negative spread
            double inOutSpreadPercent = Math.max(100.0 * (bestAskLevel.getPrice() - bestBidLevel.getPrice()) / bestAskLevel.getPrice(), 0);

            double targetProfitPercentConsiderSpread = 100.0 * (benchmarkQuote.getBid() - bestAskLevel.getPrice()) / benchmarkQuote.getBid()
                    - EXIT_DIFF_PERCENT.doubleValue() - inOutSpreadPercent;
            double bestLevelUsdPnl = bestAskLevel.getAmount() * getQuoteCurrencyPriceUsd(instrument) * targetProfitPercentConsiderSpread / 100.0;
            Double diffBetweenStraightAndMultidex = straightTargetProfitPercent != null ? targetProfitPercentConsiderSpread - straightTargetProfitPercent : null;

            List<String> dexes = bestAskLevel.getPath().stream().map(dexPathItem -> dexPathItem.getDexPair().getDex().name()).collect(Collectors.toList());

            return new TargetProfitSpreadResponse(targetProfitPercentConsiderSpread, inOutSpreadPercent, bestAskLevel, bestMultiplier, bestLevelUsdPnl, multidex, diffBetweenStraightAndMultidex, dexes);
        }
        return null;
    }

    private static class SpreadHuntPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 119431464570454330L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            if (swapPosition.getPositionStatus() == PositionStatus.SWAP_PERFORMED){
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
            } else if (swapPosition.getPositionStatus() == PositionStatus.REVERSE_SWAP_PERFORMED) {
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
                swapPosition.setTotalExitFeeUsd(exitTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
