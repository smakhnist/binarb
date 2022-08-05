package com.aa.binarb.service.dexrt;

import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.service.dexrt.api.entity.PriceResponse;
import com.aa.binarb.service.dexrt.api.message.DexOfferRT;

public interface IDexRTPriceUpdateListener {
    void onPriceUpdate(InstrumentKey instrumentKey, DexOfferRT dexOfferRT);
}
