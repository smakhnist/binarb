package com.aa.binarb.service.dexrt;


import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.service.dexrt.api.entity.PriceResponse;

import java.util.List;
import java.util.Map;

public interface DexRTService{
    void subscribe(List<Double> actualAmountMultipliers, Map<String, Number> tradesizes,
                   IDexRTPriceUpdateListener iDexRTPriceUpdateListener);
    PriceResponse getLastPrice(InstrumentKey instrumentKey, double amount);
    Map<Double, PriceResponse> getOfferToPriceResponse(InstrumentKey instrumentKey);
    void stop();
}
