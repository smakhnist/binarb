package com.aa.binarb.service.swap;

import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.dexserver.DexPriceServerImpl;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.service.util.InstrumentUtil;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor
@Slf4j
public abstract class AbstractBinarbExecutionManager implements BinarbExecutionManager {
    private final PnlAndSpreadCalculator pnlAndSpreadCalculator;

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;

    @ReloadableValue("${binarb.entry.diff.percent}")
    protected double ENTRY_DIFF_PERCENT;

    @ReloadableValue("${binarb.exit.diff.percent}")
    protected double EXIT_DIFF_PERCENT;

    @ReloadableValue("${binarb.entry.min.desired.profit.percent}")
    protected double MIN_DESIRED_PROFIT_PERCENT;

    @ReloadableValue("${binarb.trading.slippage.percent}")
    protected Double SLIPPAGE_PERCENT; // slippage for exiting out of position

    @ReloadableValue("${binarb.entry.max.quote.time.diff.seconds}")
    protected double ENTRY_MAX_QUOTE_TIME_DIFF_SECONDS;

    private static final Map<String, String> ENTRY_TOKENS;

    static {
        Map<String, String> entryTokens = new HashMap<>();
        entryTokens.put("BNB", "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c");
        entryTokens.put("BUSD", "0xe9e7cea3dedca5984780bafc599bd69add087d56");
        ENTRY_TOKENS = Collections.unmodifiableMap(entryTokens);
    }

    protected final SwapPositionRepository swapPositionRepository;
    protected final SwapTransactionRepository swapTransactionRepository;
    protected final CoinSwapService coinSwapService;
    protected final DexPriceServerImpl dexPriceServer;
    protected final HealthMonitor healthMonitor;
    protected final AuditService auditService;
    protected final DatabankService databankService;

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        long diffSeconds = (priceRecord.getPrimaryDexAskTime().getTime() - priceRecord.getBenchmarkTime().getTime()) / 1000;
        if (Math.abs(diffSeconds) > ENTRY_MAX_QUOTE_TIME_DIFF_SECONDS) {
            String message = String.format("There is a significant time gap in quotes for instrument %s. Diff seconds: %s. Dex time: %s, Benchmark time: %s",
                    priceRecord.getInstrument(), diffSeconds,
                    new Date(priceRecord.getPrimaryDexAskTime().getTime()),
                    new Date(priceRecord.getBenchmarkTime().getTime()));

            auditService.audit(AuditType.PRICE_TIME_GAP, message, priceRecord.getInstrument());
            return false;
        }

        double diffPercent = priceRecord.calculateAndGetDiffPercent();
        return diffPercent >= ENTRY_DIFF_PERCENT;
    }

    @Override
    public abstract boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord) {
        String coinFrom = InstrumentUtil.getCoinFromPair(instrument.getPair());
        double tradeSize = getTradeSize(coinFrom);
        String entryTokenId = ENTRY_TOKENS.get(coinFrom);

        SwapPosition swapPosition = new SwapPosition();
        swapPosition.setCreatedDate(new Date());
        swapPosition.setEntryPriceRecord(entryPriceRecord);
        swapPosition.setTokenFrom(entryTokenId);
        swapPosition.setTokenTo(instrument.getPrimaryDexTokenId());
        swapPosition.setInstrumentId(instrument.getId());
        swapPosition.setInstrument(instrument.getPair());
        swapPosition.setPositionStatus(PositionStatus.SWAP_INITIALIZED);

        double askPriceEntryFloor = entryPriceRecord.getPrimaryDexAsk();

        // lets calculate acceptable slippage percent. we want at minimum 1% in worst scenario
        double acceptableSlippagePercent = entryPriceRecord.calculateAndGetDiffPercent() - EXIT_DIFF_PERCENT - pnlAndSpreadCalculator.currentInOutSpreadPercent(entryPriceRecord) - MIN_DESIRED_PROFIT_PERCENT;
        swapPosition.setEntrySlippagePercent(acceptableSlippagePercent);

        double minAmountOut = calculateMinAmountOut(tradeSize, askPriceEntryFloor, true, acceptableSlippagePercent);
        swapPositionRepository.save(swapPosition);

        SwapTransaction entryTransaction = coinSwapService.swap(swapPosition.getId(),
                entryTokenId, instrument.getPrimaryDexTokenId(),
                instrument.getPair(), tradeSize, minAmountOut, askPriceEntryFloor, TransactionType.ENTRY,
                new ChangePositionStatusTransactionHandler(PositionStatus.SWAP_PERFORMED, PositionStatus.SWAP_ERROR));

        swapPosition.setEntryTransactionId(entryTransaction.getId());

        swapPositionRepository.save(swapPosition);
        return swapPosition;
    }

    @Override
    public abstract void closePosition(SwapPosition position, PriceRecord exitPriceRecord);

    protected double calculateMinAmountOut(double tradesize, double price, boolean isEntry, double slippagePercent) {
        double minAmountOut = isEntry ? tradesize / price : tradesize * price;
        minAmountOut = minAmountOut - (minAmountOut / 100) * slippagePercent;
        return minAmountOut;
    }

    private double getTradeSize(String coinName) {
        Number tradeSize = TRADESIZE.get(coinName);
        if (tradeSize == null) {
            throw new RuntimeException(String.format("Unable to get tradeSize for %s", coinName));
        }
        return tradeSize.doubleValue();
    }
}
