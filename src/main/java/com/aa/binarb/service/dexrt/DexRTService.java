package com.aa.binarb.service.dexrt;


import com.aa.binarb.domain.InstrumentKey;
import com.aa.dexrt.api.DexOfferRT;

import java.util.List;
import java.util.Map;

public interface DexRTService{
    void subscribe(List<Double> actualAmountMultipliers, Map<String, Number> tradesizes,
                   IDexRTPriceUpdateListener iDexRTPriceUpdateListener);
    DexOfferRT getLastPrice(InstrumentKey instrumentKey);
    void stop();
}
