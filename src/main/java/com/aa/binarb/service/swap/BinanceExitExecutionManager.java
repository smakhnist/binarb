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
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.service.transfer.BlockchainTransferService;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Conditional(StrategyType.BINANCE_EXIT_CONDITION.class)
public class BinanceExitExecutionManager extends AbstractBinarbExecutionManager {

    private final BlockchainTransferService blockchainTransferService;

    public BinanceExitExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository,
                                       BlockchainTransferService blockchainTransferService, BlockchainSwapService blockchainSwapService, HealthMonitor healthMonitor,
                                       AuditService auditService, DatabankService databankService, PnlAndSpreadCalculator pnlAndSpreadCalculator) {
        super(pnlAndSpreadCalculator, swapPositionRepository, swapTransactionRepository, blockchainSwapService, healthMonitor, auditService, databankService);
        this.blockchainTransferService = blockchainTransferService;
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getPositionStatus() == PositionStatus.SWAP_PERFORMED;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        // todo kaniztra send to binance
        position.setPositionStatus(PositionStatus.BINANCE_DEPOSIT_INIT);
        position.setStatusChangeListener(new BinanceExitPositionStatusChangeListener());

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());
        blockchainTransferService.transfer(instrument.getBinanceBaseCoinTokenId(), instrument.getPrimaryDexTokenId(), entryTransaction.getActualAmountOut());

        // todo coinSwapService.transfer(..., new ChangePositionStatusTransactionHandler(BINANCE_DEPOSIT_FAILED, BINANCE_DEPOSIT_DONE))

        swapPositionRepository.save(position);
    }

    private static class BinanceExitPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 5407613927128154587L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            PositionStatus positionStatus = swapPosition.getPositionStatus();

            if (positionStatus == PositionStatus.BINANCE_DEPOSIT_DONE) {
                swapPosition.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_INIT);
                try {
                    // todo binanceBroker.placeOrder() logic
                } catch (Exception e) {
                    swapPosition.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_FAILED);
                } finally {
                    swapPositionRepository.save(swapPosition);
                }
            } else if (positionStatus == PositionStatus.BINANCE_EXCHANGE_DONE) {
                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }
    }

}
