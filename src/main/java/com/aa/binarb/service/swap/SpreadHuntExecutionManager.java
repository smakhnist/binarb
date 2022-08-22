package com.aa.binarb.service.swap;

import java.util.Map;

import com.aa.binarb.domain.IDexOfferLevel;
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
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.multidex.MultiDexOfferLevel;
import com.aa.binarb.service.swap.multidex.MultiDexPriceService;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.Triple;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.dexrt.api.DexOfferRT;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class SpreadHuntExecutionManager extends AbstractBinarbExecutionManager {

    private static final String EXIT_DIFF_PERCENTS_DEFAULT_KEY = "DEFAULT";

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    @ReloadableValue("#{${binarb.exit.diff.percent}}")
    private Number EXIT_DIFF_PERCENT;

    @ReloadableValue("${binarb.trading.exit.slippage.percent}")
    private Double EXIT_SLIPPAGE_PERCENT; // slippage for exiting out of position

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository,
                                      SwapTransactionRepository swapTransactionRepository,
                                      BlockchainSwapService blockchainSwapService,
                                      QuoteCurrencyHelper quoteCurrencyHelper,
                                      HealthMonitor healthMonitor, MultiDexPriceService multiDexPriceService, AuditService auditService,
                                      DexRTService dexRTService) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, multiDexPriceService,auditService, dexRTService);
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {
        return super.openPosition(instrument, entryPriceRecord, checkEntryPositionResponse, StrategyType.SPREAD_HUNT,
                new SpreadHuntPositionStatusChangeListener());
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        // todo we need more elegant way to avoid XXXBNB pairs for contract swap
        if (StrategyType.SPREAD_HUNT.getSwapMethod().isContract() && instrument.getQuoteCurrency().equals("BNB")) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        if (priceRecord.getPrimaryDexOfferRT() == null || priceRecord.getBenchmarkQuote() == null) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        DatabankQuote benchmarkQuote = priceRecord.getBenchmarkQuote();
        DexOfferRT dexOfferRT = priceRecord.getPrimaryDexOfferRT();

        Triple<Double, Double, IDexOfferLevel> targetProfitTriple = getTargetProfitSpread(dexOfferRT.getOfferLevels(), benchmarkQuote);
        assert targetProfitTriple != null;
        double targetProfitPercentConsiderSpread = targetProfitTriple.getV1();
        double inOutSpreadPercent = targetProfitTriple.getV2();
        IDexOfferLevel bestLevel = targetProfitTriple.getV3();

        if (targetProfitPercentConsiderSpread > -10) {
            Map<Double, MultiDexOfferLevel> multiDexOffers = multiDexPriceService.getOffers(instrument);
            if (multiDexOffers != null) {
                Triple<Double, Double, IDexOfferLevel> multidexTargetProfitTriple = getTargetProfitSpread(multiDexOffers, benchmarkQuote);
                if (multidexTargetProfitTriple != null) {
                    double multidexTargetProfitPercent =  multidexTargetProfitTriple.getV1();
                    healthMonitor.getMultidexDiffRelDexPrice().put(instrument.getKey(),multidexTargetProfitPercent - targetProfitPercentConsiderSpread);
                    if (multidexTargetProfitPercent > 100 || multidexTargetProfitPercent < -100) {
                        System.out.println(multidexTargetProfitTriple); //debug
                    }
                    if (multidexTargetProfitPercent > targetProfitPercentConsiderSpread) {
                        targetProfitPercentConsiderSpread = multidexTargetProfitTriple.getV1();
                        inOutSpreadPercent = multidexTargetProfitTriple.getV2();
                        bestLevel = multidexTargetProfitTriple.getV3();
                    }
                }
            }
        }

        double bestLevelUsdPnl = bestLevel.getAmount() * getQuoteCurrencyPriceUsd(instrument) * targetProfitPercentConsiderSpread / 100.0;
        double multiplier = bestLevel.getAmount() / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
        // todo if targetProfitPercentConsiderSpread > 0.0 we need apply multidex

        // check whether potential profit is bigger than MIN_DESIRED_PROFIT_PERCENT
        if (targetProfitPercentConsiderSpread >= MIN_DESIRED_PROFIT_PERCENT + MIN_ENTRY_SLIPPAGE_PERCENT) {
            log.info("targetProfitPercentConsiderSpread={} for {}. Initiating an entry trade", targetProfitPercentConsiderSpread, instrument.getPair());

            // check expected return in USD
            if (MIN_DESIRED_USD_PNL != null) {
                if (bestLevelUsdPnl < MIN_DESIRED_USD_PNL) {
                    log.info("expectedUsdPnl for {} is {}. Skip entry", instrument.getPair(), bestLevelUsdPnl);
                    return CheckEntryPositionResponse.noEntry(targetProfitPercentConsiderSpread);
                }
            }

            return CheckEntryPositionResponse.builder()
                    .response(true)
                    .projectedGrossPnlUsd(bestLevelUsdPnl)
                    .bestDexEntryLevel(bestLevel)
                    .expectedGrossPnlPercent(targetProfitPercentConsiderSpread)
                    .inOutSpreadPercent(inOutSpreadPercent)
                    .multiplier(multiplier)
                    .build();
        } else {
            return CheckEntryPositionResponse.noEntry(targetProfitPercentConsiderSpread);
        }
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        double tradeSize = position.getSize();
        DexOfferLevel dexOfferLevel = priceRecord.getPrimaryDexOfferRT().getOfferLevels().get(tradeSize);
        double diffPercent = 100.0 * (priceRecord.getBenchmarkQuote().getBid() - dexOfferLevel.getAsk()) / priceRecord.getBenchmarkQuote().getBid();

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

        IDexOfferLevel exitLevel = exitPriceRecord.getPrimaryDexOfferRT().getOfferLevels().get(position.getSize());
        double bidPriceExitFloor = exitLevel.getBid();

        // check price multidex
        IDexOfferLevel multidexLevel = multiDexPriceService.getOffer(instrument, exitAmountIn);
        if (multidexLevel != null && multidexLevel.getBid() > bidPriceExitFloor) {
            exitLevel = multidexLevel;
        }

        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPriceExitFloor, false, EXIT_SLIPPAGE_PERCENT);
        SwapTransaction exitTransaction = blockchainSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), instrument.getPrimaryDexInfo(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor,
                exitLevel, SWAP_GAS_PRICE, TransactionType.EXIT, StrategyType.SPREAD_HUNT.getSwapMethod(),
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }

    private Triple<Double, Double, IDexOfferLevel> getTargetProfitSpread(Map<Double, ? extends IDexOfferLevel> offerLevels, DatabankQuote benchmarkQuote) {
        IDexOfferLevel bestLevel = null;
        double bestLevelPnl = -Double.MAX_VALUE; // yes, not Double.MIN_VALUE
        for (Map.Entry<Double, ? extends IDexOfferLevel> entryLevel : offerLevels.entrySet()){
            IDexOfferLevel level = entryLevel.getValue();
            double levelSpread = level.getAsk() - level.getBid();
            double val = level.getAmount() * (benchmarkQuote.getBid() - level.getAsk() - levelSpread);
            if (val > bestLevelPnl){
                bestLevelPnl = val;
                bestLevel = level;
            }
            if (bestLevel != null) {
                double inOutSpreadPercent = 100.0 * (bestLevel.getAsk() - bestLevel.getBid()) / bestLevel.getAsk();

                double targetProfitPercentConsiderSpread = 100.0 * (benchmarkQuote.getBid() - bestLevel.getAsk()) / benchmarkQuote.getBid()
                        - EXIT_DIFF_PERCENT.doubleValue() - inOutSpreadPercent;
                return new Triple<>(targetProfitPercentConsiderSpread, inOutSpreadPercent, bestLevel);
            }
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
