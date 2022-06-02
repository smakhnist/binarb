package com.aa.binarb.service.swap;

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
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.price.service.BlockChainPriceService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class SpreadHuntExecutionManager extends AbstractBinarbExecutionManager {

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository,
                                      SwapTransactionRepository swapTransactionRepository,
                                      BlockchainSwapService blockchainSwapService,
                                      HealthMonitor healthMonitor, AuditService auditService, DatabankService databankService,
                                      PnlAndSpreadCalculator pnlAndSpreadCalculator, BlockChainPriceService blockChainPriceService) {
        super(pnlAndSpreadCalculator, swapPositionRepository, swapTransactionRepository, blockchainSwapService, healthMonitor, databankService, auditService, blockChainPriceService);
    }

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument, double multiplier) {
        return super.checkEntryPosition(priceRecord, instrument, multiplier);
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, double sizeMultiplier) {
        return super.openPosition(instrument, entryPriceRecord, sizeMultiplier,
                new SpreadHuntPositionStatusChangeListener());
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        double diffPercent = priceRecord.calculateAndGetDiffPercent();
        if (position.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
            if (diffPercent < getExitDiffPercentByDex(position.getDexInfo().name())) {
                return true;
            } else {
                long positionMinutes = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000 / 60;
                return positionMinutes >= MAX_HOLDING_MINUTES;
            }
        } else {
            return false;
        }
    }

    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        if (position.getExitTransactionId() != null) {
            throw new IllegalStateException("You're trying to close position for which exit transaction has been started");
        }

        position.setPositionStatus(PositionStatus.REVERSE_SWAP_INITIALIZED);
        position.setExitPriceRecord(exitPriceRecord);
        position.setExitSlippagePercent(EXIT_SLIPPAGE_PERCENT);
        swapPositionRepository.save(position);

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());

        double exitAmountIn = entryTransaction.getActualAmountOut();
        double bidPriceExitFloor = exitPriceRecord.getPrimaryDexBid();
        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPriceExitFloor, false, EXIT_SLIPPAGE_PERCENT);
        SwapTransaction exitTransaction = blockchainSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), instrument.getExchangeTokenId(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor,
                exitPriceRecord.getPrimaryDexBidPath(), TransactionType.EXIT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }

    private static class SpreadHuntPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 119431464570454330L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            if (swapPosition.getPositionStatus() == PositionStatus.SWAP_PERFORMED){
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
            } else if (swapPosition.getPositionStatus() == PositionStatus.REVERSE_SWAP_PERFORMED) {
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
                swapPosition.setTotalExitFeeUsd(exitTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
