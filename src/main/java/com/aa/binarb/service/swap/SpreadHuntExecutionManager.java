package com.aa.binarb.service.swap;

import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.dex.DEXPriceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@Primary
public class SpreadHuntExecutionManager extends AbstractBinarbExecutionManager {

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository, CoinSwapService coinSwapService,
                                      DEXPriceService dexPriceService) {
        super(swapPositionRepository, coinSwapService, dexPriceService);
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        if (position.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
            long positionMinutes = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000 / 60;
            return calculateDiffPercent(priceRecord) < EXIT_DIFF_PERCENT || positionMinutes >= MAX_HOLDING_MINUTES;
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

        double exitAmountIn = position.getEntryTransaction().getActualAmountOut();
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
