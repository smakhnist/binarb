package com.aa.binarb.service.dexrt;

import com.aa.binarb.domain.InstrumentKey;
import com.aa.dexrt.api.DexOfferRT;

public interface IDexRTPriceUpdateListener {
    void onPriceUpdate(InstrumentKey instrumentKey, DexOfferRT dexOfferRT);
}
