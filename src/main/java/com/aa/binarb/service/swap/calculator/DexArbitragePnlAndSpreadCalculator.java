package com.aa.binarb.service.swap.calculator;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.dexrt.api.DexOfferLevel;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

@Component
@Conditional(StrategyType.DEX_ARBITRAGE_CONDITION.class)
public class DexArbitragePnlAndSpreadCalculator implements PnlAndSpreadCalculator {
    public double currentInOutSpreadPercent(PriceRecord priceRecord) {
        return 0.0;
    }

    @Override
    public double currentPnl(PriceRecord priceRecord, double entryPrice, double actualAmount) {
        DexOfferLevel offerLevel = priceRecord.getPrimaryDexOfferRT().getOfferLevels().get(actualAmount);
        return actualAmount * (priceRecord.getPrimaryDexBid() - entryPrice);
    }

    @Override
    public double calculateAndGetDiffPercent(PriceRecord priceRecord, double levelAmount) {
        double diff = priceRecord.getPrimaryDexBid() - priceRecord.getPrimaryDexAsk();
        return 100.0 * diff / priceRecord.getPrimaryDexBid();
    }
}
