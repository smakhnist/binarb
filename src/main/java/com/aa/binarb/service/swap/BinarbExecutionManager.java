package com.aa.binarb.service.swap;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.SwapPositionCustomRepository;
import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.service.PriceRecordsManager;
import com.aa.binarb.service.SwapPositonsManager;
import com.aa.binarb.spring.ReloadableValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbExecutionManager {

    @Value("#{${binarb.trading.tradesize}}")
    private Map<String, Double> TRADESIZE;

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
    private final SwapPositonsManager swapPositonsManager;
    private final PancakeExchangeSwapService pancakeExchangeSwapService;
    private final PriceRecordsManager priceRecordsManager;

    private List<String> openPositions = new ArrayList<>();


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
        List<SwapPosition> activePositions = swapPositonsManager.getActivePositions();

        for (SwapPosition position : activePositions) {
            long positionMinutes = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000 / 60;
            if (positionMinutes >= MAX_HOLDING_MINUTES) {
                SwapTransaction entryTransaction = position.getEntryTransaction();
                PriceRecord priceRecord = priceRecordsManager.loadLatest(position.getInstrument());

                double bidPrice = priceRecord.getPancakeBid();
                double exitAmountIn = entryTransaction.getActualAmountOut();
                double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPrice, false);

                SwapTransaction exitTransaction = pancakeExchangeSwapService.swap(position.getId(),
                        position.getTokenTo(), position.getTokenFrom(),
                        position.getInstrument(), exitAmountIn, exitMinAmountOut, bidPrice, false);

                position.setExitTransactionId(exitTransaction.getId());
                swapPositionRepository.save(position);
                openPositions.remove(position.getInstrument());
            }
        }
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
        Double tradesize = TRADESIZE.get(coinName.toLowerCase());
        if (tradesize == null) {
            throw new RuntimeException(String.format("Unable to get tradesize for %s", coinName));
        }
        return tradesize;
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
