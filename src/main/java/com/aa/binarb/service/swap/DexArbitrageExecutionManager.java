package com.aa.binarb.service.swap;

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
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.GasEstimator;
import com.aa.binarb.service.dexrt.DexRTDexArbService;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.dexrt.api.DexArbResponseOffers;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.dexrt.api.DexPathItem;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@Conditional(StrategyType.DEX_ARBITRAGE_CONDITION.class)
public class DexArbitrageExecutionManager extends AbstractBinarbExecutionManager {

    @ReloadableValue("${binarb.trading.dexarb.min.spread.percent}")
    private double MIN_SPREAD;

    @ReloadableValue("${binarb.trading.dexarb.min.gas.price}")
    private int MIN_GAS_PRICE;

    @ReloadableValue("${binarb.trading.dexarb.max.gas.price}")
    private int MAX_GAS_PRICE;

    private final DexRTDexArbService dexRTDexArbService;
    private final GasEstimator gasEstimator;

    public DexArbitrageExecutionManager(SwapPositionRepository swapPositionRepository,
                                        SwapTransactionRepository swapTransactionRepository,
                                        BlockchainSwapService blockchainSwapService, QuoteCurrencyHelper quoteCurrencyHelper,
                                        HealthMonitor healthMonitor, DexRTMultidexService dexRTMultidexService,
                                        AuditService auditService, DexRTService dexRTService, DexRTDexArbService dexRTDexArbService,
                                        GasEstimator gasEstimator) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, auditService, dexRTService);
        this.dexRTDexArbService = dexRTDexArbService;
        this.gasEstimator = gasEstimator;
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        if (priceRecord.getIsPrimaryUpdate()) {
            Map<Double, DexOfferLevel> askLevels = priceRecord.getPrimaryDexOfferRT().getAskLevels();
            Map<Double, DexOfferLevel> bidLevels = priceRecord.getPrimaryDexOfferRT().getBidLevels();

            double bestLevelPnl = -Double.MAX_VALUE;
            Double bestAmount = null;
            Double bestSpread = null;

            for (Map.Entry<Double, DexOfferLevel> entryLevel :askLevels.entrySet()) {
                double amount = entryLevel.getKey();
                DexOfferLevel askLevel = entryLevel.getValue();
                DexOfferLevel bidLevel = bidLevels.get(amount);
                if (bidLevel != null) {
                    double spread = 100.0 * (bidLevel.getPrice() - askLevel.getPrice()) / bidLevel.getPrice();
                    double val = amount * spread;
                    if (val > bestLevelPnl) {
                        bestLevelPnl = val;
                        bestSpread = spread;
                        bestAmount = amount;
                    }
                }
            }

            if (bestSpread != null) {
                double multiplier = bestAmount / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();

                if (bestSpread >= MIN_SPREAD * multiplier) {
                    DexArbResponseOffers dexArbResponseOffers = dexRTDexArbService.getOffers(instrument, bestAmount, priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber());
                    if (dexArbResponseOffers != null && !CollectionUtils.isEmpty(dexArbResponseOffers.getOffers())) {
                        double bestPnlUsd = Double.NEGATIVE_INFINITY;
                        double bestGrossPnlUsd = Double.NEGATIVE_INFINITY;
                        DexOfferLevel bestLevel = null;
                        for (DexOfferLevel dexOfferLevel : dexArbResponseOffers.getOffers()) {
                            double adjusted_price = dexOfferLevel.getPrice() + (dexOfferLevel.getPrice() / 100) * MIN_ENTRY_SLIPPAGE_PERCENT;
                            double pnl = dexOfferLevel.getAmount() / adjusted_price - dexOfferLevel.getAmount();
                            double gasUsd = gasEstimator.estimateGasUsd(dexOfferLevel.getPath(), MIN_GAS_PRICE);
                            double grossPnlUsd = pnl * getQuoteCurrencyPriceUsd(instrument);
                            double pnlUsd = grossPnlUsd - gasUsd;
                            if (pnlUsd > bestPnlUsd) {
                                bestPnlUsd = pnlUsd;
                                bestLevel = dexOfferLevel;
                                bestGrossPnlUsd = grossPnlUsd;
                            }
                        }

                        if (bestLevel != null) {
                            if (bestPnlUsd >= MIN_DESIRED_USD_PNL) {
                                double gasUsd = 0;
                                int gasPrice = MAX_GAS_PRICE;

                                for (; gasPrice >= MIN_GAS_PRICE ; gasPrice--) {
                                    gasUsd = gasEstimator.estimateGasUsd(bestLevel.getPath(), gasPrice);
                                    double pnlUsdWithGas = bestGrossPnlUsd - gasUsd;
                                    if (pnlUsdWithGas >= MIN_DESIRED_USD_PNL) {
                                        break;
                                    }
                                }


                                double min_pnl = (MIN_DESIRED_USD_PNL + gasUsd) / getQuoteCurrencyPriceUsd(instrument);
                                double min_price = bestAmount / (min_pnl + bestAmount);
                                double slippage = 100 * (min_price - bestLevel.getPrice()) / min_price;

                                log.info(String.format("Dex Arb swap. Instrument:%s, price:%.5f, amount:%s, bid:%.5f, ask: %.5f, path:%s",
                                        instrument, bestLevel.getPrice(), bestAmount, bidLevels.get(bestAmount).getPrice(),
                                        askLevels.get(bestAmount).getPrice(), bestLevel.getPath()));

                                return CheckEntryPositionResponse.builder().
                                        gasPrice(gasPrice)
                                        .multiplier(multiplier)
                                        .multidex(false)
                                        .response(true)
                                        .projectedGrossPnlUsd(bestGrossPnlUsd)
                                        .bestDexEntryLevel(bestLevel)
                                        .entryDexes(bestLevel.getPath().stream().map(dexPathItem -> dexPathItem.getDexPair().getDex().name()).collect(Collectors.toList()))
                                        .expectedGrossPnlPercent(bestSpread)
                                        .slippage(slippage)
                                        .inOutSpreadPercent(0.0)
                                        .diffBetweenStraigtAndMultidex(0.0)
                                        .build();
                            }

                        }

                    }
                }

                return CheckEntryPositionResponse.noEntry(bestSpread);
            }

        }

        return CheckEntryPositionResponse.noEntry(0.0);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getPositionStatus() == PositionStatus.SWAP_PERFORMED;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {
        return super.openPosition(instrument, entryPriceRecord, checkEntryPositionResponse, StrategyType.DEX_ARBITRAGE, new DexArbitragePositionStatusChangeListener());
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        position.setPositionStatus(PositionStatus.FINISHED);
        PositionPnlCalculatorUtil.calculateAndSetDexArbPnlUsd(position);
        swapPositionRepository.save(position);
    }

    protected void auditDiffPercent(PriceRecord priceRecord, double diffPercent, Instrument instrument) {
        // todo (logic for audit is differ from spread_hunt / binance_exit)
    }

    private TargetProfitSpreadResponse getTargetProfitSpread(Map<Double, DexOfferLevel> askLevels,
                                                             Map<Double, DexOfferLevel> bidLevels,
                                                             Instrument instrument) {
        DexOfferLevel bestAskLevel = null;
        DexOfferLevel bestBidLevel = null;

        double bestLevelPnl = -Double.MAX_VALUE; // yes, not Double.MIN_VALUE
        for (Map.Entry<Double, DexOfferLevel> entryLevel :askLevels.entrySet()){
            double amount = entryLevel.getKey();
            DexOfferLevel askLevel = entryLevel.getValue();
            DexOfferLevel bidLevel = bidLevels.get(amount);
            double spread = 100.0 * (askLevel.getPrice() - bidLevel.getPrice()) / askLevel.getPrice();
            if (spread > bestLevelPnl){
                bestLevelPnl = spread;
                bestAskLevel = askLevel;
                bestBidLevel = bidLevel;
            }

            if (bestAskLevel != null) {
                double bestLevelUsdPnl = bestAskLevel.getAmount() * getQuoteCurrencyPriceUsd(instrument) * spread / 100.0;

                List<String> dexes = new ArrayList<>();
                dexes.addAll(bestAskLevel.getPath().stream().map(dexPathItem -> dexPathItem.getDexPair().getDex().name()).collect(Collectors.toList()));
                dexes.addAll(bestBidLevel.getPath().stream().map(dexPathItem -> dexPathItem.getDexPair().getDex().name()).collect(Collectors.toList()));

                return new TargetProfitSpreadResponse(spread, spread, bestAskLevel, bestLevelUsdPnl, true, 0.0, dexes);
            }
        }

        return null;
    }


    public static class DexArbitragePositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 3398034173979032390L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            if (swapPosition.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
