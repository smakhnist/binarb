package com.aa.binarb.service.swap;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.service.PriceRecordsManager;
import com.aa.binarb.service.SwapPositionsManager;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.spring.ReloadableValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbExecutionManager {

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    private Map<String, Number> TRADESIZE;

    @ReloadableValue("${binarb.trading.slippage.percent}")
    private Double SLIPPAGE_PERCENT;

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;


    private static final Map<String, String> ENTRY_TOKENS;
    static {
        Map<String, String> entryTokens = new HashMap<>();
        entryTokens.put("BNB", "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c");
        entryTokens.put("BUSD", "0xe9e7cea3dedca5984780bafc599bd69add087d56");
        ENTRY_TOKENS = Collections.unmodifiableMap(entryTokens);
    }
    private final SwapPositionRepository swapPositionRepository;
    private final SwapPositionsManager swapPositionsManager;
    private final PancakeExchangeSwapService pancakeExchangeSwapService;
    private final PriceRecordsManager priceRecordsManager;
    private final PancakeService pancakeService;

    private final Set<String> openPositions = new HashSet<>();


    public void execute(Instrument instrument, double askPrice) {
        if (!openPositions.contains(instrument.getDatabankInstrument())) {
            String coinFrom = getCoinFrom(instrument.getDatabankInstrument());
            double tradesize = getTradesize(coinFrom);
            String entryTokenId = ENTRY_TOKENS.get(coinFrom);

            SwapPosition swapPosition = new SwapPosition();
            swapPosition.setEntryPrice(askPrice);
            swapPosition.setTokenFrom(entryTokenId);
            swapPosition.setTokenTo(instrument.getPancakeTokenId());
            swapPosition.setInstrument(instrument.getDatabankInstrument());

            swapPositionRepository.save(swapPosition);
            openPositions.add(instrument.getDatabankInstrument());

            double minAmountOut = calculateMinAmountOut(tradesize, askPrice, true);

            SwapTransaction entryTransaction = pancakeExchangeSwapService.swap(swapPosition.getId(),
                    entryTokenId, instrument.getPancakeTokenId(),
                    instrument.getDatabankInstrument(), tradesize, minAmountOut, askPrice, true);

            swapPosition.setEntryTransactionId(entryTransaction.getId());
            swapPositionRepository.save(swapPosition);

        }
    }

    @Scheduled(fixedDelayString = "${binarb.trading.check.close.delay}")
    public void checkClosePositions() {
        List<SwapPosition> activePositions = swapPositionsManager.getActivePositions();

        for (SwapPosition position : activePositions) {
            if (position.getExitTransaction() == null) { // There may be error in exitTransaction
                long positionMinutes = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000 / 60;
                if (positionMinutes >= MAX_HOLDING_MINUTES) {
                    closePosition(position);
                }
            }
        }
    }

    private void closePosition(SwapPosition position) {
        SwapTransaction entryTransaction = position.getEntryTransaction();
        PriceRecord priceRecord = priceRecordsManager.getLatest(position.getInstrument());
        double bidPrice;
        if (priceRecord == null || priceRecord.getPancakeBid() == null) {
            bidPrice = pancakeService.bidPrice(position.getTokenTo(), getCoinFrom(position.getInstrument())).getPrice();
        }else {
            bidPrice = priceRecord.getPancakeBid();
        }
        double exitAmountIn = entryTransaction.getActualAmountOut();
        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPrice, false);

        SwapTransaction exitTransaction = pancakeExchangeSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), exitAmountIn, exitMinAmountOut, bidPrice, false);

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
        openPositions.remove(position.getInstrument());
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
