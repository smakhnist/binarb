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
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class SpreadHuntExecutionManager extends AbstractBinarbExecutionManager {

    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    @ReloadableValue("${binarb.entry.spread_hunt.entry.max.spread.percent}")
    private Double MAX_SPREAD_ON_ENTRY_PERCENT;

    @Value("#{${binarb.price.amounts}}") // not @ReloadableValue. Restart of engine is mandatory!
    protected Map<String, Number> AMOUNTS;

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository,
                                      SwapTransactionRepository swapTransactionRepository,
                                      CoinSwapService coinSwapService,
                                      HealthMonitor healthMonitor, AuditService auditService, DatabankService databankService,
                                      PnlAndSpreadCalculator pnlAndSpreadCalculator) {
        super(pnlAndSpreadCalculator, swapPositionRepository, swapTransactionRepository, coinSwapService, healthMonitor, auditService, databankService);
    }

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        boolean chekEntryPosition = super.checkEntryPosition(priceRecord, instrument);
        if (MAX_SPREAD_ON_ENTRY_PERCENT != null) {
            if (chekEntryPosition) {
                double primaryDexSpreadPercent = priceRecord.calculatePrimarySpreadPercent();
                if (primaryDexSpreadPercent < MAX_SPREAD_ON_ENTRY_PERCENT){
                    log.info("Spread for {} is {}. Initiating an entry trade", instrument.getPair(), primaryDexSpreadPercent);
                    return true;
                } else {
                    auditService.audit(AuditType.SKIP_TRADE_BY_SPREAD,
                            String.format("Skip signal by spread. Current spread:%.2f, max spread:%.2f", primaryDexSpreadPercent, MAX_SPREAD_ON_ENTRY_PERCENT),
                            priceRecord.getInstrument());
                    return false;
                }
            } else {
                return false;
            }
        } else {
           return chekEntryPosition;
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

    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord) {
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
        SwapTransaction exitTransaction = coinSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor, TransactionType.EXIT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        //better to set QuoteCurrencyUsd it in ChangePositionStatusTransactionHandler
        String instrument = exitPriceRecord.getInstrument();
        String quoteCurrency = Instrument.getQuoteCurrency(instrument);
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

                // setPnl
                SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
                double pnl = (exitTransaction.getExecutionPrice() - entryTransaction.getExecutionPrice()) * exitTransaction.getActualAmountOut();
                swapPosition.setPnl(pnl);

                // set quoteCurrencyUsd and pnlUsd
                String instrument = swapPosition.getInstrument();
                String quoteCurrency = Instrument.getQuoteCurrency(instrument);
                DatabankService databankService = ApplicationContextProvider.get().getBean(DatabankService.class);
                Double quoteCurrencyPrice = QuoteCurrencyHelper.getQuoteCurrencyPrice(databankService, quoteCurrency);
                if (quoteCurrencyPrice != null) {
                    swapPosition.setQuoteCurrencyUsd(quoteCurrencyPrice);
                    swapPosition.setPnlUsd(pnl * quoteCurrencyPrice);
                }

                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
