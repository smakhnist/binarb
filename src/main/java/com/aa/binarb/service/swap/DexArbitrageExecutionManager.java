package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.price.service.BlockChainPriceService;
import com.aa.binarb.service.databank.DatabankService;

import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Conditional(StrategyType.DEX_ARBITRAGE_CONDITION.class)
public class DexArbitrageExecutionManager extends AbstractBinarbExecutionManager {

    public DexArbitrageExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository,
                                        BlockchainSwapService blockchainSwapService, HealthMonitor healthMonitor, AuditService auditService,
                                        DatabankService databankService, PnlAndSpreadCalculator pnlAndSpreadCalculator, BlockChainPriceService blockChainPriceService) {
        super(pnlAndSpreadCalculator, swapPositionRepository, swapTransactionRepository, blockchainSwapService, healthMonitor, databankService, auditService, blockChainPriceService);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getPositionStatus() == PositionStatus.SWAP_PERFORMED;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, double sizeMultiplier) {
        throw new NotImplementedException("todo");
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        // todo kaniztra. Reusing logic from SpreadHuntExecutionManager, but sending to exit dex floor with price exitPriceRecord.benchmarkBid
        throw new NotImplementedException("todo");
    }
}
