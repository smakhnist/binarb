package com.aa.binarb.service.swap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import com.aa.binarb.configuration.ConfigurationConstants;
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
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.audit.domain.DiffAuditObj;
import com.aa.binarb.service.audit.domain.ScaleProjectionObj;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.domain.SwapMethod;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.dexrt.api.message.DexOfferRT;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor
@Slf4j
public abstract class AbstractBinarbExecutionManager implements BinarbExecutionManager {

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;

    @ReloadableValue("${binarb.entry.min.desired.profit.percent}")
    protected double MIN_DESIRED_PROFIT_PERCENT;

    @ReloadableValue("${binarb.entry.min.desired.profit.usd}")
    protected Double MIN_DESIRED_USD_PNL;

    @ReloadableValue("${binarb.trading.min.entry.slippage.percent}")
    protected Double MIN_ENTRY_SLIPPAGE_PERCENT; // minimal slippage for position entry

    @ReloadableValue("${binarb.transactions.swap.gas.price}")
    protected Integer SWAP_GAS_PRICE;

    @ReloadableValue("${binarb.transactions.swap.gas.price.dex.liquidity}")
    protected Integer SWAP_GAS_PRICE_ON_DEX_LIQUIDITY;

    @ReloadableValue("${binarb.trading.entry.extra.gas.per.gross.pnl.dollar.point}")
    protected Integer EXTRA_GAS_PER_GROSS_PNL_DOLLAR_POINT; // extra gas premium per each 1 USD of projected pnl gross

    @ReloadableValue("#{${binarb.trading.entry.extra.gas.skip.list}}")
    protected List<String> DO_NOT_ADD_EXTRA_GAS_PAIRS_LIST;

    protected final PnlAndSpreadCalculator pnlAndSpreadCalculator;
    protected final SwapPositionRepository swapPositionRepository;
    protected final SwapTransactionRepository swapTransactionRepository;
    protected final BlockchainSwapService blockchainSwapService;
    protected final HealthMonitor healthMonitor;

    // just for auditing alpha background
    @ReloadableValue("${binarb.audit.diffPercent.value}")
    private Double AUDIT_DIFF_PERCENT_VALUE;

    protected final AuditService auditService;
    private final Executor auditHelperExecutor = Executors.newSingleThreadExecutor();
    private final DexRTService dexRTService;

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument, double multiplier) {
        double diffPercent = pnlAndSpreadCalculator.calculateAndGetDiffPercent(priceRecord);
        if (AUDIT_DIFF_PERCENT_VALUE != null) {
            auditDiffPercent(priceRecord, diffPercent, instrument);
        }

        // check whether potential profit is bigger than MIN_DESIRED_PROFIT_PERCENT
        double spread = pnlAndSpreadCalculator.currentInOutSpreadPercent(priceRecord);
        double targetProfitConsiderSpread = pnlAndSpreadCalculator.calculateAndGetDiffPercent(priceRecord) - getSpreadHuntExitDiffPercentByDex(instrument.getPrimaryDexInfo().name()) - spread;
        if (targetProfitConsiderSpread >= MIN_DESIRED_PROFIT_PERCENT + MIN_ENTRY_SLIPPAGE_PERCENT) {
            log.info("Spread for {} is {}, targetProfitConsiderSpread={}. Initiating an entry trade", instrument.getPair(), spread, targetProfitConsiderSpread);

            // check expected return in USD
            if (MIN_DESIRED_USD_PNL != null) {
                double expectedUsdPnl = getAnyStableTradeSize() * multiplier * targetProfitConsiderSpread / 100.0;
                if (expectedUsdPnl < MIN_DESIRED_USD_PNL){
                    log.info("expectedUsdPnl for {} is {}. Skip entry", instrument.getPair(), expectedUsdPnl);
                    return false;
                }
            }
            return true;
        } else {
            return false;
        }
    }

    protected void auditDiffPercent(PriceRecord priceRecord, double diffPercent, Instrument instrument) {
         if (diffPercent >= AUDIT_DIFF_PERCENT_VALUE &&
             healthMonitor.getCurrentDiffPercent().getOrDefault(instrument.getKey(), -100.0) < AUDIT_DIFF_PERCENT_VALUE// prev value
             ) {

            double benchmarkSpreadPercent = 100.0 * (priceRecord.getBenchmarkAsk() - priceRecord.getBenchmarkBid()) / priceRecord.getBenchmarkAsk();
            DiffAuditObj diffAuditObj = DiffAuditObj.builder()
                    .priceRecord(priceRecord)
                    .inOutSpreadPercent(pnlAndSpreadCalculator.currentInOutSpreadPercent(priceRecord))
                    .benchmarkSpreadPercent(benchmarkSpreadPercent)
                    .build();
            auditService.audit(AuditType.DIFF_PERCENT, "diffPercent: " + diffPercent, instrument.getKey().toString(), diffAuditObj);

            auditHelperExecutor.execute(() -> {
                try {
                    List<DexOfferRT> bidOfferList = new ArrayList<>(dexRTService.getOfferToPriceResponse(instrument.getKey()).values());

                    Map<Double, Double> amountToDiffPercent = new LinkedHashMap<>(bidOfferList.size());
                    Map<Double, Double> amountToSpreadPercent = new LinkedHashMap<>(bidOfferList.size());
                    for (DexOfferRT bidOffer : bidOfferList) {
                        double thisDiffPercent = 100.0 * (priceRecord.getBenchmarkBid() - bidOffer.getAsk()) / priceRecord.getBenchmarkBid();
                        amountToDiffPercent.put(bidOffer.getAmount(), thisDiffPercent);
                        double thisDiffSpread = 100.0 * (bidOffer.getAsk() - bidOffer.getBid()) / bidOffer.getAsk();
                        amountToSpreadPercent.put(bidOffer.getAmount(), thisDiffSpread);
                    }
                    ScaleProjectionObj build = ScaleProjectionObj.builder()
                            .diffPercent(diffPercent)
                            .amountToDiffPercent(amountToDiffPercent)
                            .amountToSpreadPercent(amountToSpreadPercent)
                            .offerList(bidOfferList)
                            .build();
                    auditService.audit(AuditType.SCALE_PROJECTION, "", instrument.getKey().toString(), build);
                } catch (Exception e) {
                    log.error("Error on SCALE_PROJECTION audit:", e);
                }
            });
        }
    }

    @Override
    public abstract boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    public abstract SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, double sizeMultiplier);

    protected SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, double sizeMultiplier, StrategyType strategyType,
                                        PositionStatusChangeListener positionStatusChangeListener) {
        String coinFrom = instrument.getQuoteCurrency();
        double tradeSize = getTradeSize(coinFrom) * sizeMultiplier;
        String entryTokenId = ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(coinFrom);

        SwapPosition swapPosition = new SwapPosition();
        swapPosition.setCreatedDate(NtpDateProvider.getAsDate());
        swapPosition.setEntryPriceRecord(entryPriceRecord);
        swapPosition.setTokenFrom(entryTokenId);
        swapPosition.setTokenTo(instrument.getPrimaryDexTokenId());
        swapPosition.setInstrumentId(instrument.getId());
        swapPosition.setInstrument(instrument.getPair());
        swapPosition.setSize(tradeSize);
        swapPosition.setSetupMultiplier(sizeMultiplier);
        swapPosition.setDexInfo(instrument.getPrimaryDexInfo());
        swapPosition.setStatusChangeListener(positionStatusChangeListener);
        swapPosition.setPositionStatus(PositionStatus.SWAP_INITIALIZED);

        double entryDiffPercent = pnlAndSpreadCalculator.calculateAndGetDiffPercent(entryPriceRecord);
        swapPosition.setEntryDiffPercent(entryDiffPercent);

        double inOutSpreadPercent = pnlAndSpreadCalculator.currentInOutSpreadPercent(entryPriceRecord);
        swapPosition.setEntryInOutSpreadPercent(inOutSpreadPercent);

        final double minDesiredProfitPercent = MIN_DESIRED_PROFIT_PERCENT;
        swapPosition.setMinDesiredProfitPercent(minDesiredProfitPercent);

        // calculating acceptable slippage percent. we want at minimum MIN_DESIRED_PROFIT_PERCENT % in worst scenario.
        double expectedGrossPnlPercent = entryDiffPercent - getSpreadHuntExitDiffPercentByDex(instrument.getPrimaryDexInfo().name()) - inOutSpreadPercent;
        double acceptableSlippagePercent = expectedGrossPnlPercent - minDesiredProfitPercent;
        // for spread_hunt we must roughly limit acceptableSlippagePercent to prevent dangerous negative spread outliers (when ask far below bid)
        // in order to reduce risks and considerably loss trades, let's limit by MIN_ENTRY_SLIPPAGE_PERCENT + MIN_DESIRED_PROFIT_PERCENT
        acceptableSlippagePercent = (inOutSpreadPercent >= 0.0) ? acceptableSlippagePercent : Math.min(acceptableSlippagePercent, MIN_ENTRY_SLIPPAGE_PERCENT + minDesiredProfitPercent);
        swapPosition.setEntrySlippagePercent(acceptableSlippagePercent);

        double projectedGrossPnlUsd = expectedGrossPnlPercent * getAnyStableTradeSize() * sizeMultiplier / 100.0;
        swapPosition.setEntryProjectedGrossPnlUsd(projectedGrossPnlUsd);
        int extraGasPrice = (int) (Optional.ofNullable(EXTRA_GAS_PER_GROSS_PNL_DOLLAR_POINT).orElse(0) * projectedGrossPnlUsd);
        extraGasPrice = Optional.ofNullable(DO_NOT_ADD_EXTRA_GAS_PAIRS_LIST).orElse(List.of()).contains(instrument.getPair()) ? 0 : extraGasPrice;
        swapPosition.setEntryExtraGasPrice(extraGasPrice);

        double askPriceEntryFloor = entryPriceRecord.getPrimaryDexAsk();
        double minAmountOut = calculateMinAmountOut(tradeSize, askPriceEntryFloor, true, acceptableSlippagePercent);
        StopWatch2 stopWatch = new StopWatch2();
        swapPositionRepository.save(swapPosition);
        log.info("save SwapPosition {} millis", stopWatch.stop());

        int gasPrice = (Boolean.TRUE.equals(entryPriceRecord.getIsPrimaryUpdate()) ? SWAP_GAS_PRICE_ON_DEX_LIQUIDITY : SWAP_GAS_PRICE) + extraGasPrice;

        SwapMethod swapMethod = strategyType == StrategyType.DEX_ARBITRAGE ? SwapMethod.SWAP_CYCLE_BY_CONTRACT : SwapMethod.SWAP_BY_CONTRACT;

        SwapTransaction entryTransaction = blockchainSwapService.swap(swapPosition.getId(),
                entryTokenId, instrument.getPrimaryDexTokenId(),
                instrument.getPair(), instrument.getPrimaryDexInfo(), tradeSize, minAmountOut, askPriceEntryFloor,
                entryPriceRecord.getPrimaryDexAskPath(), gasPrice, TransactionType.ENTRY, swapMethod,
                new ChangePositionStatusTransactionHandler(PositionStatus.SWAP_PERFORMED, PositionStatus.SWAP_ERROR));

        swapPosition.setEntryTransactionId(entryTransaction.getId());

        swapPositionRepository.save(swapPosition);
        return swapPosition;
    }

    protected double getSpreadHuntExitDiffPercentByDex(String dexName) {
        return 0.0;
    }

    @Override
    public abstract void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument);

    protected double calculateMinAmountOut(double tradesize, double price, boolean isEntry, double slippagePercent) {
        double minAmountOut = isEntry ? tradesize / price : tradesize * price;
        minAmountOut = minAmountOut - (minAmountOut / 100) * slippagePercent;
        return minAmountOut;
    }

    private double getAnyStableTradeSize() {
        for (String stableCoinName : ConfigurationConstants.STABLES_COINS) {
            Number val = TRADESIZE.get(stableCoinName);
            if (val != null) {
                return val.doubleValue();
            }
        }
        throw new RuntimeException("Unable to get any stable coin tradeSize");
    }

    private double getTradeSize(String coinName) {
        Number tradeSize = TRADESIZE.get(coinName);
        if (tradeSize == null) {
            throw new RuntimeException(String.format("Unable to get tradeSize for %s", coinName));
        }
        return tradeSize.doubleValue();
    }
}
