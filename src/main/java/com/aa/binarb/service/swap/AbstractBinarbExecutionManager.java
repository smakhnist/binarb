package com.aa.binarb.service.swap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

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
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.audit.domain.DiffAuditObj;
import com.aa.binarb.service.audit.domain.ScaleProjectionObj;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.price.service.BlockChainPriceService;
import com.aa.binarb.service.blockchain.price.service.entities.PriceResponse;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.CollectionUtils;

@RequiredArgsConstructor
@Slf4j
public abstract class AbstractBinarbExecutionManager implements BinarbExecutionManager {

    private static final String EXIT_DIFF_PERCENTS_DEFAULT_KEY = "DEFAULT";

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;

    @ReloadableValue("#{${binarb.exit.diff.percents}}")
    private Map<String, Number> EXIT_DIFF_PERCENTS;

    @ReloadableValue("${binarb.entry.min.desired.profit.percent}")
    protected double MIN_DESIRED_PROFIT_PERCENT;

    @ReloadableValue("${binarb.entry.min.desired.profit.percent}")
    protected Double MIN_DESIRED_USD_PNL;

    @ReloadableValue("${binarb.trading.min.entry.slippage.percent}")
    protected Double MIN_ENTRY_SLIPPAGE_PERCENT; // minimal slippage for position entry

    @ReloadableValue("${binarb.trading.exit.slippage.percent}")
    protected Double EXIT_SLIPPAGE_PERCENT; // slippage for exiting out of position

    @ReloadableValue("${binarb.entry.max.quote.time.diff.seconds}")
    protected double ENTRY_MAX_QUOTE_TIME_DIFF_SECONDS;

    protected final PnlAndSpreadCalculator pnlAndSpreadCalculator;
    protected final SwapPositionRepository swapPositionRepository;
    protected final SwapTransactionRepository swapTransactionRepository;
    protected final BlockchainSwapService blockchainSwapService;
    protected final HealthMonitor healthMonitor;

    // just for auditing alpha background
    @ReloadableValue("${binarb.audit.diffPercent.value}")
    private Double AUDIT_DIFF_PERCENT_VALUE;

    @ReloadableValue("#{${binarb.audit.scaleAmountList}}")
    private List<Number> AUDIT_SCALE_AMOUNT_LIST;

    protected final AuditService auditService;
    private final Executor auditHelperExecutor = Executors.newSingleThreadExecutor();
    private final BlockChainPriceService blockChainPriceService;

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument, double multiplier) {
        long diffSeconds = (priceRecord.getPrimaryDexTime().getTime() - priceRecord.getBenchmarkTime().getTime()) / 1000;
        if (Math.abs(diffSeconds) > ENTRY_MAX_QUOTE_TIME_DIFF_SECONDS) {
            String message = String.format("There is a significant time gap in quotes for instrument %s. Diff seconds: %s. Dex time: %s, Benchmark time: %s",
                    priceRecord.getInstrument(), diffSeconds,
                    priceRecord.getPrimaryDexTime(),
                    priceRecord.getBenchmarkTime());
            return false;
        }

        double diffPercent = priceRecord.calculateAndGetDiffPercent();
        if (AUDIT_DIFF_PERCENT_VALUE != null) {
            auditDiffPercent(priceRecord, diffPercent, instrument);
        }

        // check whether potential profit is bigger than MIN_DESIRED_PROFIT_PERCENT
        double spread = pnlAndSpreadCalculator.currentInOutSpreadPercent(priceRecord);
        double targetProfitConsiderSpread = priceRecord.calculateAndGetDiffPercent() - getExitDiffPercentByDex(instrument.getPrimaryDexInfo().name()) - spread;
        if (targetProfitConsiderSpread >= MIN_DESIRED_PROFIT_PERCENT + MIN_ENTRY_SLIPPAGE_PERCENT) {
            log.info("Spread for {} is {}, targetProfitConsiderSpread={}. Initiating an entry trade", instrument.getPair(), spread, targetProfitConsiderSpread);

            // check expected return in USD
            if (MIN_DESIRED_USD_PNL != null) {
                double thisCoinTradeSize = TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
                double pnlCoin = targetProfitConsiderSpread * thisCoinTradeSize / 100;
                double expectedUsdPnl = pnlCoin * (getAnyStableTradeSize() / thisCoinTradeSize);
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

    private void auditDiffPercent(PriceRecord priceRecord, double diffPercent, Instrument instrument) {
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

            if (!CollectionUtils.isEmpty(AUDIT_SCALE_AMOUNT_LIST)){
                auditHelperExecutor.execute(() -> {
                    try {
                        // get amounts request
                        double thisCoinTradeSize = TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
                        double multiplierPerUSD = thisCoinTradeSize / getAnyStableTradeSize();
                        List<Number> auditScaleAmountListRequest = AUDIT_SCALE_AMOUNT_LIST.stream().map(x -> x.doubleValue() * multiplierPerUSD).collect(Collectors.toList());

                        List<PriceResponse> bidOfferList = new ArrayList<>();
                        for (Number amount : auditScaleAmountListRequest) {
                            bidOfferList.add(blockChainPriceService.getPrice(instrument, amount.doubleValue()));
                        }

                        Map<Double, Double> amountToDiffPercent = new LinkedHashMap<>(bidOfferList.size());
                        Map<Double, Double> amountToSpreadPercent = new LinkedHashMap<>(bidOfferList.size());
                        for (PriceResponse bidOffer : bidOfferList) {
                            double thisDiffPercent = 100.0 * (priceRecord.getBenchmarkBid() - bidOffer.getAskPrice()) / priceRecord.getBenchmarkBid();
                            amountToDiffPercent.put(bidOffer.getAmount(), thisDiffPercent);
                            double thisDiffSpread = 100.0 * (bidOffer.getAskPrice() - bidOffer.getBidPrice()) / bidOffer.getAskPrice();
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
    }

    @Override
    public abstract boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    public abstract SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, double sizeMultiplier);

    protected SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, double sizeMultiplier, PositionStatusChangeListener positionStatusChangeListener) {
        String coinFrom = instrument.getQuoteCurrency();
        double tradeSize = getTradeSize(coinFrom);
        String entryTokenId = ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(coinFrom);

        SwapPosition swapPosition = new SwapPosition();
        swapPosition.setCreatedDate(NtpDateProvider.getAsDate());
        swapPosition.setEntryPriceRecord(entryPriceRecord);
        swapPosition.setTokenFrom(entryTokenId);
        swapPosition.setTokenTo(instrument.getPrimaryDexTokenId());
        swapPosition.setInstrumentId(instrument.getId());
        swapPosition.setInstrument(instrument.getPair());
        swapPosition.setSize(entryPriceRecord.getPrimaryDexAskSize());
        swapPosition.setSetupMultiplier(sizeMultiplier);
        swapPosition.setDexInfo(instrument.getPrimaryDexInfo());
        swapPosition.setStatusChangeListener(positionStatusChangeListener);
        swapPosition.setPositionStatus(PositionStatus.SWAP_INITIALIZED);

        double entryDiffPercent = entryPriceRecord.calculateAndGetDiffPercent();
        swapPosition.setEntryDiffPercent(entryDiffPercent);

        double inOutSpreadPercent = pnlAndSpreadCalculator.currentInOutSpreadPercent(entryPriceRecord);
        swapPosition.setEntryInOutSpreadPercent(inOutSpreadPercent);

        final double minDesiredProfitPercent = MIN_DESIRED_PROFIT_PERCENT;
        swapPosition.setMinDesiredProfitPercent(minDesiredProfitPercent);

        // calculating acceptable slippage percent. we want at minimum MIN_DESIRED_PROFIT_PERCENT % in worst scenario.
        double acceptableSlippagePercent = entryDiffPercent - getExitDiffPercentByDex(instrument.getPrimaryDexInfo().name()) - inOutSpreadPercent - minDesiredProfitPercent;
        // we must roughly limit acceptableSlippagePercent to prevent dangerous negative spread outliers (when ask far below bid)
        // in order to reduce risks and considerably loss trades, let's limit by MIN_ENTRY_SLIPPAGE_PERCENT + MIN_DESIRED_PROFIT_PERCENT
        acceptableSlippagePercent = (inOutSpreadPercent > 0.0) ? acceptableSlippagePercent : Math.min(acceptableSlippagePercent, MIN_ENTRY_SLIPPAGE_PERCENT + minDesiredProfitPercent);
        swapPosition.setEntrySlippagePercent(acceptableSlippagePercent);

        double askPriceEntryFloor = entryPriceRecord.getPrimaryDexAsk();
        double minAmountOut = calculateMinAmountOut(tradeSize, askPriceEntryFloor, true, acceptableSlippagePercent);
        StopWatch2 stopWatch = new StopWatch2();
        swapPositionRepository.save(swapPosition);
        log.info("save SwapPosition {} millis", stopWatch.stop());

        SwapTransaction entryTransaction = blockchainSwapService.swap(swapPosition.getId(),
                entryTokenId, instrument.getPrimaryDexTokenId(),
                instrument.getPair(), instrument.getExchangeTokenId(), tradeSize, minAmountOut, askPriceEntryFloor,
                entryPriceRecord.getPrimaryDexAskPath(), TransactionType.ENTRY,
                new ChangePositionStatusTransactionHandler(PositionStatus.SWAP_PERFORMED, PositionStatus.SWAP_ERROR));

        swapPosition.setEntryTransactionId(entryTransaction.getId());

        swapPositionRepository.save(swapPosition);
        return swapPosition;
    }

    protected double getExitDiffPercentByDex(String dexName) {
        return EXIT_DIFF_PERCENTS.getOrDefault(dexName, EXIT_DIFF_PERCENTS.get(EXIT_DIFF_PERCENTS_DEFAULT_KEY)).doubleValue();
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
