package com.aa.binarb.service.dexrt;


import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.dexrt.api.message.DexOfferRT;

import java.util.List;
import java.util.Map;

public interface DexRTService{
    void subscribe(StrategyType strategyType, List<Double> actualAmountMultipliers, Map<String, Number> tradesizes,
                   IDexRTPriceUpdateListener iDexRTPriceUpdateListener);
    DexOfferRT getLastPrice(InstrumentKey instrumentKey, double amount);
    Map<Double, DexOfferRT> getOfferToPriceResponse(InstrumentKey instrumentKey);
    void stop();
}
