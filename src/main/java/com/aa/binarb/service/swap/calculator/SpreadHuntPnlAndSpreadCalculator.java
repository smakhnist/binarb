package com.aa.binarb.service.swap.calculator;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

@Component
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class SpreadHuntPnlAndSpreadCalculator implements PnlAndSpreadCalculator {
    public double currentInOutSpreadPercent(PriceRecord priceRecord) {
        return priceRecord.calculatePrimarySpreadPercent();
    }

    @Override
    public double currentPnl(PriceRecord priceRecord, double actualAmount) {
        return (priceRecord.getPrimaryDexAsk() - priceRecord.getPrimaryDexBid()) * actualAmount;
    }
}
