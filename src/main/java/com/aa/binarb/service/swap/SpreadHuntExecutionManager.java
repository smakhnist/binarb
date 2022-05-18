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
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.price.service.BlockChainPriceService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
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

    @ReloadableValue("${binarb.trading.maxSimultaneousTransactionsPerCoreCurrency}")
    private Integer MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY;

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository,
                                      SwapTransactionRepository swapTransactionRepository,
                                      SwapPositionCoreService swapPositionCoreService, BlockchainSwapService blockchainSwapService,
                                      HealthMonitor healthMonitor, AuditService auditService, DatabankService databankService,
                                      PnlAndSpreadCalculator pnlAndSpreadCalculator, BlockChainPriceService blockChainPriceService) {
        super(pnlAndSpreadCalculator, swapPositionRepository, swapPositionCoreService, swapTransactionRepository, blockchainSwapService, healthMonitor, databankService, auditService, blockChainPriceService);
    }

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        boolean chekEntryPosition = super.checkEntryPosition(priceRecord, instrument);
        if (chekEntryPosition) {
            if (MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY != null){
                int progressPositionsAmountOfQuoteCurrency = swapPositionCoreService.getProgressPositionsAmountOfQuoteCurrency(instrument.getQuoteCurrency());
                if (progressPositionsAmountOfQuoteCurrency >= MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY) {
                    log.info("There are already {} simultaneous positions in progress for quote currency {}", progressPositionsAmountOfQuoteCurrency, instrument.getQuoteCurrency());
                    return false;
                }
            }
            // check whether potential profit is bigger than MIN_DESIRED_PROFIT_PERCENT
            double spread = pnlAndSpreadCalculator.currentInOutSpreadPercent(priceRecord);
            double targetProfitConsiderSpread = priceRecord.calculateAndGetDiffPercent() - EXIT_DIFF_PERCENT - spread;
            if (targetProfitConsiderSpread >= MIN_DESIRED_PROFIT_PERCENT) {
                log.info("Spread for {} is {}, targetProfitConsiderSpread={}. Initiating an entry trade", instrument.getPair(), spread, targetProfitConsiderSpread);
                return true;
            } else {
                auditService.audit(AuditType.SKIP_TRADE_BY_SPREAD,
                        String.format("Skip signal by spread. Current spread: %.2f, targetProfitConsiderSpread: %.2f", spread, targetProfitConsiderSpread),
                        instrument.getKey().toString());
                return false;
            }
        } else {
            return false;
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

    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        if (position.getExitTransactionId() != null) {
            throw new IllegalStateException("You're trying to close position for which exit transaction has been started");
        }

        position.setPositionStatus(PositionStatus.REVERSE_SWAP_INITIALIZED);
        position.setExitPriceRecord(exitPriceRecord);
        position.setStatusChangeListener(new SpreadHuntPositionStatusChangeListener());
        position.setExitSlippagePercent(SLIPPAGE_PERCENT);
        swapPositionRepository.save(position);

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());

        double exitAmountIn = entryTransaction.getActualAmountOut();
        double bidPriceExitFloor = exitPriceRecord.getPrimaryDexBid();
        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPriceExitFloor, false, SLIPPAGE_PERCENT);
        SwapTransaction exitTransaction = blockchainSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), instrument.getExchangeTokenId(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor,
                exitPriceRecord.getPrimaryDexBidPath(), TransactionType.EXIT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        //better to set QuoteCurrencyUsd it in ChangePositionStatusTransactionHandler
        String quoteCurrency = instrument.getQuoteCurrency();
        Double quoteCurrencyPrice = QuoteCurrencyHelper.getQuoteCurrencyPrice(databankService, quoteCurrency);
        position.setQuoteCurrencyUsd(quoteCurrencyPrice);

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }

    private static class SpreadHuntPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 119431464570454330L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            if (swapPosition.getPositionStatus() == PositionStatus.REVERSE_SWAP_PERFORMED) {
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
