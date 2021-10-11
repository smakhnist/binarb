package com.aa.binarb.service.swap;

import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.dex.DEXPriceService;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(value=StrategyType.STRATEGY_TYPE_PROPERTY, havingValue = StrategyType.DEX_ARBITRAGE)
public class DexArbitrageExecutionManager extends AbstractBinarbExecutionManager {
    public DexArbitrageExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository,
                                        CoinSwapService coinSwapService, DEXPriceService dexPriceService) {
        super(swapPositionRepository, swapTransactionRepository, coinSwapService, dexPriceService);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getPositionStatus() == PositionStatus.SWAP_PERFORMED;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord) {
        // todo kaniztra. Reusing logic from SpreadHuntExecutionManager, but sending to exit dex floor with price exitPriceRecord.benchmarkBid
        throw new NotImplementedException("todo");
    }
}
