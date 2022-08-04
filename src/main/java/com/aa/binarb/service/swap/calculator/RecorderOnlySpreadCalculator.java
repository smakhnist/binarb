package com.aa.binarb.service.swap.calculator;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

@Component
@Conditional(StrategyType.RECORDER_ONLY_CONDITION.class)
public class RecorderOnlySpreadCalculator implements PnlAndSpreadCalculator {
    public double currentInOutSpreadPercent(PriceRecord priceRecord) {
        return 0.0;
    }

    @Override
    public double currentPnl(PriceRecord priceRecord, double entryPrice, double actualAmount) {
        return 0.0;
    }

    @Override
    public double calculateAndGetDiffPercent(PriceRecord priceRecord) {
        return 0.0;
    }
}
