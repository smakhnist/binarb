package com.aa.binarb.service.swap.calculator;

import com.aa.binarb.domain.PriceRecord;

public interface PnlAndSpreadCalculator {
    double currentInOutSpreadPercent(PriceRecord priceRecord);
    double currentPnl(PriceRecord priceRecord, double entryPrice, double actualAmount);

    double calculateAndGetDiffPercent(PriceRecord priceRecord, double levelAmount);
}
