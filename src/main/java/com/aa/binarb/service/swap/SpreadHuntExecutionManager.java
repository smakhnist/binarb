package com.aa.binarb.service.swap;

import java.util.Map;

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
import com.aa.binarb.service.blockchain.domain.SwapMethod;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.dexrt.api.DexOfferLevel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class SpreadHuntExecutionManager extends AbstractBinarbExecutionManager {

    private static final String EXIT_DIFF_PERCENTS_DEFAULT_KEY = "DEFAULT";

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    @ReloadableValue("#{${binarb.exit.diff.percents}}")
    private Map<String, Number> EXIT_DIFF_PERCENTS;

    @ReloadableValue("${binarb.trading.exit.slippage.percent}")
    private Double EXIT_SLIPPAGE_PERCENT; // slippage for exiting out of position

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository,
                                      SwapTransactionRepository swapTransactionRepository,
                                      BlockchainSwapService blockchainSwapService,
                                      HealthMonitor healthMonitor, AuditService auditService,
                                      DexRTService dexRTService) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, healthMonitor, auditService, dexRTService);
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {
        return super.openPosition(instrument, entryPriceRecord, checkEntryPositionResponse, StrategyType.SPREAD_HUNT,
                new SpreadHuntPositionStatusChangeListener());
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        return CheckEntryPositionResponse.noEntry(); // todo
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        double tradeSize = position.getSize();
        DexOfferLevel dexOfferLevel = priceRecord.getPrimaryDexOfferRT().getOfferLevels().get(tradeSize);
        double diffPercent = 100.0 * (priceRecord.getBenchmarkQuote().getBid() - dexOfferLevel.getAsk()) / priceRecord.getBenchmarkQuote().getBid();

        if (position.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
            if (diffPercent < getSpreadHuntExitDiffPercentByDex(position.getDexInfo().name())) {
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

        DexOfferLevel exitLevel = exitPriceRecord.getPrimaryDexOfferRT().getOfferLevels().get(position.getSize());
        double bidPriceExitFloor = exitLevel.getBid();

        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPriceExitFloor, false, EXIT_SLIPPAGE_PERCENT);
        SwapTransaction exitTransaction = blockchainSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), instrument.getPrimaryDexInfo(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor,
                exitLevel.getBidPath(), SWAP_GAS_PRICE, TransactionType.EXIT, SwapMethod.SWAP_DIRECT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }

    protected double getSpreadHuntExitDiffPercentByDex(String dexName) {
        return EXIT_DIFF_PERCENTS.getOrDefault(dexName, EXIT_DIFF_PERCENTS.get(EXIT_DIFF_PERCENTS_DEFAULT_KEY)).doubleValue();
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
