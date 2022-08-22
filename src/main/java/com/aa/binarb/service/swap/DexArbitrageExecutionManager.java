package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.multidex.MultiDexPriceService;
import com.aa.binarb.spring.ApplicationContextProvider;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Conditional(StrategyType.DEX_ARBITRAGE_CONDITION.class)
public class DexArbitrageExecutionManager extends AbstractBinarbExecutionManager {

    public DexArbitrageExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository,
                                        BlockchainSwapService blockchainSwapService, QuoteCurrencyHelper quoteCurrencyHelper,
                                        HealthMonitor healthMonitor, MultiDexPriceService multiDexPriceService, AuditService auditService, DexRTService dexRTService) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, multiDexPriceService, auditService, dexRTService);
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        return CheckEntryPositionResponse.noEntry(0.0);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getPositionStatus() == PositionStatus.SWAP_PERFORMED;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {
        return super.openPosition(instrument, entryPriceRecord, checkEntryPositionResponse, StrategyType.DEX_ARBITRAGE, new DexArbitragePositionStatusChangeListener());
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        position.setPositionStatus(PositionStatus.FINISHED);
        swapPositionRepository.save(position);
    }

    protected void auditDiffPercent(PriceRecord priceRecord, double diffPercent, Instrument instrument) {
        // todo (logic for audit is differ from spread_hunt / binance_exit)
    }

    public static class DexArbitragePositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 3398034173979032390L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            if (swapPosition.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
