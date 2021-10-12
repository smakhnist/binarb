package com.aa.binarb.service.swap;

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
import com.aa.binarb.service.dex.DEXPriceService;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@ConditionalOnProperty(value = StrategyType.STRATEGY_TYPE_PROPERTY, havingValue = StrategyType.SPREAD_HUNT)
public class SpreadHuntExecutionManager extends AbstractBinarbExecutionManager {

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    @ReloadableValue("${binarb.exit.diff.percent}")
    private double EXIT_DIFF_PERCENT;

    @Value("${binarb.entry.spread_hunt.consider.spread}")
    private boolean IS_CONSIDER_SPREAD;

    @Value("${binarb.entry.max.diff.time.seconds}")
    private double ENTRY_MAX_DIFF_SECONDS;

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository,
                                      CoinSwapService coinSwapService, DEXPriceService dexPriceService) {
        super(swapPositionRepository, swapTransactionRepository, coinSwapService, dexPriceService);
    }

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord) {
        long diffSeconds = (priceRecord.getTime().getTime() - priceRecord.getBenchmarkTime().getTime()) / 1000;
        if (diffSeconds <= ENTRY_MAX_DIFF_SECONDS) {
            if (!IS_CONSIDER_SPREAD) {
                return super.checkEntryPosition(priceRecord);
            } else {
                throw new NotImplementedException("IS_CONSIDER_SPREAD isn't implemented yet");
            }
        }
        return false;
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        if (position.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
            if (calculateDiffPercent(priceRecord) < EXIT_DIFF_PERCENT) {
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
//        position.setPositionStatusChangeListener(new PositionStatusChangeListener() {
//
//            private static final long serialVersionUID = 119431464570454330L;
//
//            @Override
//            public void accept(SwapPosition swapPosition, PositionStatus positionStatus) {
//                if (positionStatus == PositionStatus.REVERSE_SWAP_PERFORMED) {
//                    swapPosition.setPositionStatus(PositionStatus.FINISHED);
//                    swapPositionRepository.save(swapPosition);
//                }
//            }
//        });
        swapPositionRepository.save(position);

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());

        double exitAmountIn = entryTransaction.getActualAmountOut();
        Double bidPriceExitFloor = exitPriceRecord.getPrimaryDexBid();
        if (bidPriceExitFloor == null) {
            bidPriceExitFloor = dexPriceService.bidPrice(position.getTokenTo(), getCoinFrom(position.getInstrument())).getPrice();
        }
        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPriceExitFloor, false);
        SwapTransaction exitTransaction = coinSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor, TransactionType.EXIT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }
}
