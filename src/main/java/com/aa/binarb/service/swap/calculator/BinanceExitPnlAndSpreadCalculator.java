package com.aa.binarb.service.swap.calculator;

import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

@Component
@Conditional(StrategyType.BINANCE_EXIT_CONDITION.class)
public class BinanceExitPnlAndSpreadCalculator implements PnlAndSpreadCalculator {
    @Override
    public double currentInOutSpreadPercent(PriceRecord priceRecord) {
        // yes 0.0 cause for binance_exit spread is already considered
        return 0.0;
    }

    @Override
    public double currentPnl(PriceRecord priceRecord, double entryPrice, double actualAmount) {
        return actualAmount * (priceRecord.getBenchmarkQuote().getBid() - entryPrice);
    }

    @Override
    public double calculateAndGetDiffPercent(PriceRecord priceRecord, double levelAmount) {
        double diff = priceRecord.getBenchmarkQuote().getBid() - priceRecord.getPrimaryDexOfferRT().getOfferLevels().get(levelAmount).getAsk();
        return 100.0 * diff / priceRecord.getBenchmarkQuote().getBid();
    }
}
