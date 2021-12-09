package com.aa.binarb.service.swap.calculator;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

@Component
@Conditional(StrategyType.BINANCE_EXIT_CONDITION.class)
public class BinanceExitPnlAndSpreadCalculator implements PnlAndSpreadCalculator {
    @Override
    public double currentInOutSpreadPercent(PriceRecord priceRecord) {
        double diff = priceRecord.getPrimaryDexAsk() - priceRecord.getBenchmarkBid();
        return 100.0 * diff / priceRecord.getPrimaryDexAsk();
    }
}
