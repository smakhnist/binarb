package com.aa.binarb.service.swap.strategies;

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
import com.aa.binarb.service.blockchain.GasEstimator;
import com.aa.binarb.service.dexrt.DexRTDexArbService;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.instruments.instrumentsFilter.DefaultInstrumentsFilter;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.PositionPnlCalculatorUtil;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.dexrt.api.DexArbResponseOffers;
import com.aa.dexrt.api.DexOfferLevel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
public class DexArbitrageStrategy extends AbstractBinarbStrategy {

    @ReloadableValue("${binarb.trading.dexarb.min.spread.percent}")
    private double MIN_SPREAD;

    @ReloadableValue("${binarb.trading.dexarb.min.gas.price}")
    private double MIN_GAS_PRICE;

    @ReloadableValue("${binarb.trading.dexarb.max.gas.price}")
    private double MAX_GAS_PRICE;

    @ReloadableValue("${binarb.trading.dexarb.gas.price.step}")
    private double GAS_PRICE_STEP;

    private final DexRTDexArbService dexRTDexArbService;
    private final GasEstimator gasEstimator;

    public DexArbitrageStrategy(SwapPositionRepository swapPositionRepository,
                                SwapTransactionRepository swapTransactionRepository,
                                BlockchainSwapService blockchainSwapService,
                                QuoteCurrencyHelper quoteCurrencyHelper,
                                HealthMonitor healthMonitor,
                                DexRTMultidexService dexRTMultidexService,
                                DefaultInstrumentsFilter defaultInstrumentsFilter,
                                AuditService auditService,
                                DexRTService dexRTService,
                                DexRTDexArbService dexRTDexArbService,
                                GasEstimator gasEstimator) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, defaultInstrumentsFilter, auditService, dexRTService, StrategyType.DEX_ARBITRAGE);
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
                if (multiplier == CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL) {
                    log.info("Skip the trade because control multiplier has the best pnl");
                    return CheckEntryPositionResponse.noEntry(bestSpread);
                }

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

                                double gasPrice = MAX_GAS_PRICE;
                                for (; gasPrice >= MIN_GAS_PRICE ; gasPrice-=GAS_PRICE_STEP) {
                                    gasUsd = gasEstimator.estimateGasUsd(bestLevel.getPath(), gasPrice);
                                    double pnlUsdWithGas = bestGrossPnlUsd - gasUsd;
                                    if (pnlUsdWithGas >= MIN_DESIRED_USD_PNL) {
                                        break;
                                    }
                                }

                                // We are ready to come out with a small loss. If it will be the same as the cost of the reject
                                double min_pnl_usd = (MIN_DESIRED_USD_PNL + gasUsd) - gasEstimator.estimateRejectGas(gasPrice);

                                double min_pnl = min_pnl_usd / getQuoteCurrencyPriceUsd(instrument);
                                double min_price = bestAmount / (min_pnl + bestAmount);
                                double slippage = 100 * (min_price - bestLevel.getPrice()) / min_price;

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
        return super.openPosition(instrument, entryPriceRecord, checkEntryPositionResponse, new DexArbitragePositionStatusChangeListener());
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
