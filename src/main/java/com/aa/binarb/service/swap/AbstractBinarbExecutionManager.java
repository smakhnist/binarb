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
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.dex.DEXPriceService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RequiredArgsConstructor
@Slf4j
public abstract class AbstractBinarbExecutionManager implements BinarbExecutionManager {
    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;

    @ReloadableValue("${binarb.trading.slippage.percent}")
    protected Double SLIPPAGE_PERCENT;

    @ReloadableValue("${binarb.entry.diff.percent}")
    protected double ENTRY_DIFF_PERCENT;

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
    protected final DEXPriceService dexPriceService;
    protected final HealthMonitor healthMonitor;

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord) {
        long diffSeconds = (priceRecord.getPrimaryDexTime().getTime() - priceRecord.getBenchmarkTime().getTime()) / 1000;
        if (Math.abs(diffSeconds) > ENTRY_MAX_QUOTE_TIME_DIFF_SECONDS) {
            return false;
        } else {
            log.warn("There is a significant time gap in quotes for instrument {}", priceRecord.getInstrument());
        }

        double diffPercent = calculateDiffPercent(priceRecord);
        healthMonitor.getCurrentDiffPercent().put(priceRecord.getInstrument(), diffPercent);
        return diffPercent >= ENTRY_DIFF_PERCENT;
    }

    @Override
    public abstract boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord) {
        String coinFrom = getCoinFrom(instrument.getDatabankInstrument());
        double tradeSize = getTradeSize(coinFrom);
        String entryTokenId = ENTRY_TOKENS.get(coinFrom);

        SwapPosition swapPosition = new SwapPosition();
        swapPosition.setCreatedDate(new Date());
        swapPosition.setEntryPriceRecord(entryPriceRecord);
        swapPosition.setTokenFrom(entryTokenId);
        swapPosition.setTokenTo(instrument.getPrimaryDexTokenId());
        swapPosition.setInstrument(instrument.getDatabankInstrument());
        swapPosition.setPositionStatus(PositionStatus.SWAP_INITIALIZED);

        double askPriceEntryFloor = entryPriceRecord.getPrimaryDexAsk();
        double minAmountOut = calculateMinAmountOut(tradeSize, askPriceEntryFloor, true);
        swapPositionRepository.save(swapPosition);

        SwapTransaction entryTransaction = coinSwapService.swap(swapPosition.getId(),
                entryTokenId, instrument.getPrimaryDexTokenId(),
                instrument.getDatabankInstrument(), tradeSize, minAmountOut, askPriceEntryFloor, TransactionType.ENTRY,
                new ChangePositionStatusTransactionHandler(PositionStatus.SWAP_PERFORMED, PositionStatus.SWAP_ERROR));

        swapPosition.setEntryTransactionId(entryTransaction.getId());

        swapPositionRepository.save(swapPosition);
        return swapPosition;
    }

    @Override
    public abstract void closePosition(SwapPosition position, PriceRecord exitPriceRecord);

    protected double calculateDiffPercent(PriceRecord priceRecord) {
        double diff = priceRecord.getBenchmarkBid() - priceRecord.getPrimaryDexAsk();
        return 100.0 * diff / priceRecord.getBenchmarkBid();
    }

    protected double calculateMinAmountOut(double tradesize, double price, boolean isEntry) {
        double minAmountOut = isEntry ? tradesize / price : tradesize * price;
        minAmountOut = minAmountOut - (minAmountOut / 100) * SLIPPAGE_PERCENT;
        return minAmountOut;
    }

    private double getTradeSize(String coinName) {
        Number tradeSize = TRADESIZE.get(coinName);
        if (tradeSize == null) {
            throw new RuntimeException(String.format("Unable to get tradeSize for %s", coinName));
        }
        return tradeSize.doubleValue();
    }

    protected String getCoinFrom(String instrument) {
        if (instrument.endsWith("BNB")) {
            return "BNB";
        } else if (instrument.endsWith("BUSD") || instrument.endsWith("USDT")) {
            return "BUSD";
        } else {
            throw new RuntimeException(String.format("Unable to recognize entry token. Instrument: %s", instrument));
        }
    }
}
