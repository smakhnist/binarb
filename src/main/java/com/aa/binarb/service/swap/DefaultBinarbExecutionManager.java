package com.aa.binarb.service.swap;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.domain.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
//@ConditionalOnProperty(value = "jobs.enabled")
public class DefaultBinarbExecutionManager implements BinarbExecutionManager {

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    private Map<String, Number> TRADESIZE;

    @ReloadableValue("${binarb.trading.slippage.percent}")
    private Double SLIPPAGE_PERCENT;

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    @ReloadableValue("${binarb.entry.diff.percent}")
    private double ENTRY_DIFF_PERCENT;

    @ReloadableValue("${binarb.exit.diff.percent}")
    private double EXIT_DIFF_PERCENT;

    @ReloadableValue("${binarb.entry.consider.spread}")
    private Boolean CONSIDER_SPREAD;

    private static final Map<String, String> ENTRY_TOKENS;
    static {
        Map<String, String> entryTokens = new HashMap<>();
        entryTokens.put("BNB", "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c");
        entryTokens.put("BUSD", "0xe9e7cea3dedca5984780bafc599bd69add087d56");
        ENTRY_TOKENS = Collections.unmodifiableMap(entryTokens);
    }
    private final SwapPositionRepository swapPositionRepository;
    private final SwapTransactionRepository swapTransactionRepository;
    private final CoinSwapService coinSwapService;
    private final DEXService DEXService;

    public boolean checkEntryPosition(PriceRecord priceRecord) {
        double diffPercent = calculateDiffPercent(priceRecord);

        return diffPercent >= ENTRY_DIFF_PERCENT;
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        if (position.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
            long positionMinutes = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000 / 60;
            return calculateDiffPercent(priceRecord) < EXIT_DIFF_PERCENT || positionMinutes >= MAX_HOLDING_MINUTES;
        } else {
            return false;
        }
    }

    private double calculateDiffPercent(PriceRecord priceRecord) {
        double diff = priceRecord.getBinanceAsk() - priceRecord.getPrimaryDexAsk();
        diff -= (priceRecord.getPrimaryDexBid() != null && Boolean.TRUE.equals(CONSIDER_SPREAD)) ? priceRecord.getPrimaryDexAsk() - priceRecord.getPrimaryDexBid() : 0.0;
        return  100.0 * diff / priceRecord.getBinanceAsk();
    }

    public SwapPosition execute(Instrument instrument, double askPrice) {
        String coinFrom = getCoinFrom(instrument.getDatabankInstrument());
        double tradesize = getTradesize(coinFrom);
        String entryTokenId = ENTRY_TOKENS.get(coinFrom);

        SwapPosition swapPosition = new SwapPosition();
        swapPosition.setEntryPrice(askPrice);
        swapPosition.setTokenFrom(entryTokenId);
        swapPosition.setTokenTo(instrument.getPrimaryDexTokenId());
        swapPosition.setInstrument(instrument.getDatabankInstrument());
        swapPosition.setPositionStatus(PositionStatus.SWAP_INITIALIZED);

        swapPositionRepository.save(swapPosition);

        double minAmountOut = calculateMinAmountOut(tradesize, askPrice, true);
        SwapTransaction entryTransaction = coinSwapService.swap(swapPosition.getId(),
                entryTokenId, instrument.getPrimaryDexTokenId(),
                instrument.getDatabankInstrument(), tradesize, minAmountOut, askPrice, TransactionType.ENTRY,
                new ChangePositionStatusTransactionHandler(PositionStatus.SWAP_PERFORMED, PositionStatus.SWAP_ERROR));

        swapPosition.setEntryTransactionId(entryTransaction.getId());

        swapPositionRepository.save(swapPosition);
        return swapPosition;
    }

    public void closePosition(SwapPosition position, @Nullable Double bidPrice) {
        if (position.getExitTransactionId() != null){
            throw new IllegalStateException("You're trying to close position for which exit transaction has been started");
        }
        position.setPositionStatus(PositionStatus.REVERSE_SWAP_INITIALIZED);
        SwapTransaction entryTransaction = swapTransactionRepository.findOneById(position.getEntryTransactionId());
        double exitAmountIn = entryTransaction.getActualAmountOut();
        if (bidPrice == null) {
            bidPrice = DEXService.bidPrice(position.getTokenTo(), getCoinFrom(position.getInstrument())).getPrice();
        }
        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPrice, false);
        SwapTransaction exitTransaction = coinSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), exitAmountIn, exitMinAmountOut, bidPrice, TransactionType.EXIT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }

    private double calculateMinAmountOut(double tradesize, double price, boolean isEntry) {
        double minAmountOut;
        if (isEntry) {
            minAmountOut = tradesize / price;
        }else {
            minAmountOut = tradesize * price;
        }
        minAmountOut = minAmountOut - (minAmountOut / 100) * SLIPPAGE_PERCENT;

        return minAmountOut;
    }

    private double getTradesize(String coinName) {
        Number tradesize = TRADESIZE.get(coinName);
        if (tradesize == null) {
            throw new RuntimeException(String.format("Unable to get tradesize for %s", coinName));
        }
        return tradesize.doubleValue();
    }

    private String getCoinFrom(String instrument) {
        if (instrument.endsWith("BNB")) {
            return "BNB";
        }else if (instrument.endsWith("BUSD") || instrument.endsWith("USDT")) {
            return "BUSD";
        }else {
            throw new RuntimeException(String.format("Unable to recognize entry token. Instrument: %s", instrument));
        }
    }
}
