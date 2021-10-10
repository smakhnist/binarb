package com.aa.binarb.service.swap;

import java.util.function.BiConsumer;

import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.dex.DEXPriceService;
import org.springframework.stereotype.Service;

@Service
public class BinanceExitExecutionManager extends AbstractBinarbExecutionManager {
    public BinanceExitExecutionManager(SwapPositionRepository swapPositionRepository,
                                       CoinSwapService coinSwapService, DEXPriceService dexPriceService) {
        super(swapPositionRepository, coinSwapService, dexPriceService);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getPositionStatus() == PositionStatus.SWAP_PERFORMED;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord) {
        // todo kaniztra send to binance
        position.setPositionStatus(PositionStatus.BINANCE_DEPOSIT_INIT);

        position.setStatusChangeListener((pos, positionStatus) -> {
            if (positionStatus == PositionStatus.BINANCE_DEPOSIT_DONE) {
                pos.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_INIT);
                try {
                    // todo binanceBroker.placeOrder() logic
                } catch (Exception e) {
                    pos.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_FAILED);
                }
            }
        });
        // todo coinSwapService.transfer(..., new ChangePositionStatusTransactionHandler(BINANCE_DEPOSIT_FAILED, BINANCE_DEPOSIT_DONE))
    }
}
