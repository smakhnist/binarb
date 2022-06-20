package com.aa.binarb.service.dexrt;

import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.service.dexrt.api.entity.PriceResponse;

public interface IDexRTPriceUpdateListener {
    void onPriceUpdate(InstrumentKey instrumentKey, PriceResponse priceResponse);
}
