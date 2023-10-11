package com.aa.binarb.service.swap.strategies;


import java.util.Map;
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
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.instruments.instrumentsFilter.InstrumentsFilter;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor
@Slf4j
public abstract class AbstractBinarbStrategy implements BinarbStrategy {

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;
    @ReloadableValue("${binarb.trading.tradesize.multipler}")
    protected Double TRADESIZE_MULTIPLIER;

    @ReloadableValue("${binarb.trading.control.tradesize.multiplier.for.skip.signal}")
    protected Double CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL;

    @ReloadableValue("${binarb.entry.min.desired.profit.percent}")
    protected double MIN_DESIRED_PROFIT_PERCENT;

    @ReloadableValue("${binarb.entry.min.desired.profit.usd}")
    protected Double MIN_DESIRED_USD_PNL;

    @ReloadableValue("${binarb.trading.min.entry.slippage.percent}")
    protected Double MIN_ENTRY_SLIPPAGE_PERCENT; // minimal slippage for position entry

    protected final SwapPositionRepository swapPositionRepository;
    protected final SwapTransactionRepository swapTransactionRepository;
    protected final BlockchainSwapService blockchainSwapService;
    private final QuoteCurrencyHelper quoteCurrencyHelper;
    protected final HealthMonitor healthMonitor;
    protected final DexRTMultidexService dexRTMultidexService;

    protected final InstrumentsFilter instrumentsFilter;
    // just for auditing alpha background
    @ReloadableValue("${binarb.audit.diffPercent.value}")
    private Double AUDIT_DIFF_PERCENT_VALUE;

    protected final AuditService auditService;
    private final Executor auditHelperExecutor = Executors.newSingleThreadExecutor();
    private final StrategyType strategyType;

    public abstract SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, CheckEntryPositionResponse checkEntryPositionResponse);
    protected SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                        CheckEntryPositionResponse checkEntryPositionResponse,
                                        PositionStatusChangeListener positionStatusChangeListener) {
        String coinFrom = instrument.getQuoteCurrency();
        Double sizeMultiplier = checkEntryPositionResponse.getMultiplier();
        double tradesizeMultiplier = TRADESIZE_MULTIPLIER != null ? TRADESIZE_MULTIPLIER : 1;
        double tradeSize = checkEntryPositionResponse.getBestDexEntryLevel().getAmount() * tradesizeMultiplier;
        tradeSize = Math.min(TRADESIZE.get(coinFrom).doubleValue(), tradeSize);
        String entryTokenId = ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(coinFrom);

        SwapPosition swapPosition = new SwapPosition();
        swapPosition.setCreatedDate(NtpDateProvider.getAsDate());
        swapPosition.setEntryPriceRecord(entryPriceRecord);
        swapPosition.setEntrySlippagePercent(checkEntryPositionResponse.getSlippage());
        swapPosition.setTokenFrom(entryTokenId);
        swapPosition.setTokenTo(instrument.getPrimaryDexTokenId());
        swapPosition.setInstrumentId(instrument.getId());
        swapPosition.setInstrument(instrument.getPair());
        swapPosition.setSize(tradeSize);
        swapPosition.setSetupMultiplier(sizeMultiplier);
        swapPosition.setStatusChangeListener(positionStatusChangeListener);
        swapPosition.setPositionStatus(PositionStatus.SWAP_INITIALIZED);
        swapPosition.setEntryDiffBetweenStraigtAndMultidex(checkEntryPositionResponse.getDiffBetweenStraigtAndMultidex());
        swapPosition.setEntryDexes(checkEntryPositionResponse.getEntryDexes());
        swapPosition.setStrategyType(strategyType);
        swapPosition.setBenchmarkExchange(checkEntryPositionResponse.getBenchmarkExchange());

        double expectedGrossPnlPercent = checkEntryPositionResponse.getExpectedGrossPnlPercent();
        swapPosition.setEntryDiffPercent(expectedGrossPnlPercent);

        double inOutSpreadPercent = checkEntryPositionResponse.getInOutSpreadPercent();
        swapPosition.setEntryInOutSpreadPercent(inOutSpreadPercent);

        swapPosition.setMinDesiredProfitPercent(MIN_DESIRED_PROFIT_PERCENT);


        double projectedGrossPnlUsd = checkEntryPositionResponse.getProjectedGrossPnlUsd();
        swapPosition.setEntryProjectedGrossPnlUsd(projectedGrossPnlUsd);

        double askPriceEntryFloor = checkEntryPositionResponse.getBestDexEntryLevel().getPrice();
        double minAmountOut = calculateMinAmountOut(tradeSize, askPriceEntryFloor, true, checkEntryPositionResponse.getSlippage());
        StopWatch2 stopWatch = new StopWatch2();
        swapPositionRepository.save(swapPosition);
        log.info("save SwapPosition {} millis", stopWatch.stop());

        double gasPrice = checkEntryPositionResponse.getGasPrice();

        SwapTransaction entryTransaction = blockchainSwapService.swap(swapPosition.getId(),
                entryTokenId,
                instrument.getPair(), tradeSize, minAmountOut, askPriceEntryFloor,
                checkEntryPositionResponse.getBestDexEntryLevel(), gasPrice, TransactionType.ENTRY,
                new ChangePositionStatusTransactionHandler(PositionStatus.SWAP_PERFORMED, PositionStatus.SWAP_ERROR));

        swapPosition.setEntryTransactionId(entryTransaction.getId());

        swapPositionRepository.save(swapPosition);
        return swapPosition;
    }

    @Override
    public abstract void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument);

    @Override
    public boolean isAllowPair(String pair) {
        return instrumentsFilter.isAllowPair(pair);
    }

    @Override
    public StrategyType getStrategyType() {
        return strategyType;
    }

    protected double calculateMinAmountOut(double tradesize, double price, boolean isEntry, double slippagePercent) {
        double minAmountOut = isEntry ? tradesize / price : tradesize * price;
        minAmountOut = minAmountOut - (minAmountOut / 100) * slippagePercent;
        return minAmountOut;
    }

    protected double getQuoteCurrencyPriceUsd(Instrument instrument) {
        return quoteCurrencyHelper.getQuoteCurrencyPrice(instrument.getQuoteCurrency());
    }

}
