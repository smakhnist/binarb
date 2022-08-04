package com.aa.binarb.service.swap.calculator;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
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
        return actualAmount * (priceRecord.getPrimaryDexBid() - entryPrice);
    }

    @Override
    public double calculateAndGetDiffPercent(PriceRecord priceRecord) {
        double diff = priceRecord.getPrimaryDexBid() - priceRecord.getPrimaryDexAsk();
        return 100.0 * diff / priceRecord.getPrimaryDexBid();
    }
}
