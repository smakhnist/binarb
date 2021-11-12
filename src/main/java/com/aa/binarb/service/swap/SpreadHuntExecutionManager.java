package com.aa.binarb.service.swap;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dexserver.DexPriceServerImpl;
import com.aa.binarb.service.dexserver.RequestType;
import com.aa.binarb.service.dexserver.api.Pair;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.util.InstrumentUtil;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class SpreadHuntExecutionManager extends AbstractBinarbExecutionManager {

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    @ReloadableValue("${binarb.exit.diff.percent}")
    private double EXIT_DIFF_PERCENT;

    @Value("${binarb.entry.spread_hunt.consider.spread}")
    private boolean IS_CONSIDER_SPREAD;

    private final Set<String> considerSpreadBidSubscriptions = new HashSet<>();

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository,
                                      CoinSwapService coinSwapService, DexPriceServerImpl dexPriceServer, HealthMonitor healthMonitor) {
        super(swapPositionRepository, swapTransactionRepository, coinSwapService, dexPriceServer, healthMonitor);
    }

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        boolean chekEntryPosition = super.checkEntryPosition(priceRecord, instrument);
        if (IS_CONSIDER_SPREAD) {
            if (chekEntryPosition) {
                // subscribe
                Pair pair = new Pair(instrument.getPair(), instrument.getPrimaryDexTokenId(), instrument.getQuoteCurrency(), priceRecord.getPrimaryDexAskSize());
                dexPriceServer.subscribe("considerSpread_for_" + instrument.getPair(),
                        Collections.singletonList(pair), RequestType.BID, null);
                considerSpreadBidSubscriptions.add(instrument.getPrimaryDexTokenId());
                DexPriceResponse dexPriceResponse = dexPriceServer.bidPrice(instrument.getPair(), instrument.getPrimaryDexTokenId(), instrument.getQuoteCurrency(),
                        priceRecord.getPrimaryDexAskSize());
                // todo
                return true;
            } else {
                boolean removed = considerSpreadBidSubscriptions.remove(instrument.getPrimaryDexTokenId());
                if (removed){
                    // todo
//                    dexPriceServer.unsubscribe();
                }
                return false;
            }

        } else {
           return chekEntryPosition;
        }
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        double diffPercent = priceRecord.calculateAndGetDiffPercent();
        if (position.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
            if (diffPercent < EXIT_DIFF_PERCENT) {
                return true;
            } else {
                long positionMinutes = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000 / 60;
                return positionMinutes >= MAX_HOLDING_MINUTES;
            }
        } else {
            return false;
        }
    }

    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord) {
        if (position.getExitTransactionId() != null) {
            throw new IllegalStateException("You're trying to close position for which exit transaction has been started");
        }

        position.setPositionStatus(PositionStatus.REVERSE_SWAP_INITIALIZED);
        position.setExitPriceRecord(exitPriceRecord);
        position.setStatusChangeListener(new SpreadHuntPositionStatusChangeListener());
        swapPositionRepository.save(position);

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());

        double exitAmountIn = entryTransaction.getActualAmountOut();
        Double bidPriceExitFloor = exitPriceRecord.getPrimaryDexBid();
        if (bidPriceExitFloor == null) {
            DexPriceResponse directBidResponse = dexPriceServer.bidPriceDirect(position.getInstrument(), position.getTokenTo(), InstrumentUtil.getCoinFromPair(position.getInstrument()), entryTransaction.getRequestedAmountIn());
            bidPriceExitFloor = directBidResponse.getPrice();
        }
        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPriceExitFloor, false);
        SwapTransaction exitTransaction = coinSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor, TransactionType.EXIT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }

    private static class SpreadHuntPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 119431464570454330L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            if (swapPosition.getPositionStatus() == PositionStatus.REVERSE_SWAP_PERFORMED) {
                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
