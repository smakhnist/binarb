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
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.dexrt.api.DexPathItem;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Conditional(StrategyType.DEX_ARBITRAGE_CONDITION.class)
public class DexArbitrageExecutionManager extends AbstractBinarbExecutionManager {

    public DexArbitrageExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository,
                                        BlockchainSwapService blockchainSwapService, QuoteCurrencyHelper quoteCurrencyHelper,
                                        HealthMonitor healthMonitor, DexRTMultidexService dexRTMultidexService, AuditService auditService, DexRTService dexRTService) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, auditService, dexRTService);
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        System.out.println(priceRecord);
        if (priceRecord.getIsPrimaryUpdate()) {
            TargetProfitSpreadResponse targetProfitSpreadResponse
             = getTargetProfitSpread(priceRecord.getPrimaryDexOfferRT().getAskLevels(),
                    priceRecord.getPrimaryDexOfferRT().getBidLevels(),
                    instrument);

            System.out.println(targetProfitSpreadResponse);
        }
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

    private TargetProfitSpreadResponse getTargetProfitSpread(Map<Double, DexOfferLevel> askLevels,
                                                             Map<Double, DexOfferLevel> bidLevels,
                                                             Instrument instrument) {
        DexOfferLevel bestAskLevel = null;
        DexOfferLevel bestBidLevel = null;

        double bestLevelPnl = -Double.MAX_VALUE; // yes, not Double.MIN_VALUE
        for (Map.Entry<Double, DexOfferLevel> entryLevel :askLevels.entrySet()){
            double amount = entryLevel.getKey();
            DexOfferLevel askLevel = entryLevel.getValue();
            DexOfferLevel bidLevel = bidLevels.get(amount);
            double spread = 100.0 * (askLevel.getPrice() - bidLevel.getPrice()) / askLevel.getPrice();
            if (spread > bestLevelPnl){
                bestLevelPnl = spread;
                bestAskLevel = askLevel;
                bestBidLevel = bidLevel;
            }

            if (bestAskLevel != null) {
                double bestLevelUsdPnl = bestAskLevel.getAmount() * getQuoteCurrencyPriceUsd(instrument) * spread / 100.0;

                List<String> dexes = new ArrayList<>();
                dexes.addAll(bestAskLevel.getPath().stream().map(dexPathItem -> dexPathItem.getDex().name()).collect(Collectors.toList()));
                dexes.addAll(bestBidLevel.getPath().stream().map(dexPathItem -> dexPathItem.getDex().name()).collect(Collectors.toList()));

                return new TargetProfitSpreadResponse(spread, spread, bestAskLevel, bestLevelUsdPnl, true, 0.0, dexes);
            }
        }

        return null;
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
