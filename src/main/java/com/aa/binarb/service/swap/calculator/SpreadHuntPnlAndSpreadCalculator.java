package com.aa.binarb.service.swap.calculator;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

@Component
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class SpreadHuntPnlAndSpreadCalculator implements PnlAndSpreadCalculator {
    public double currentInOutSpreadPercent(PriceRecord priceRecord) {
        double diff = priceRecord.getPrimaryDexAsk() - priceRecord.getPrimaryDexBid();
        return 100.0 * diff / priceRecord.getPrimaryDexAsk();
    }

    @Override
    public double currentPnl(PriceRecord priceRecord, double entryPrice, double actualAmount) {
        return actualAmount * (priceRecord.getPrimaryDexBid() - entryPrice);
    }

    @Override
    public double calculateAndGetDiffPercent(PriceRecord priceRecord, double levelAmount) {
        double diff = priceRecord.getBenchmarkQuote().getBid() - priceRecord.getPrimaryDexAsk();
        return 100.0 * diff / priceRecord.getBenchmarkQuote().getBid();
    }
}
