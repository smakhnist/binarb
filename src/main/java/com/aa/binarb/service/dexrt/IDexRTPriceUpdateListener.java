package com.aa.binarb.service.dexrt;

import com.aa.dexrt.api.DexOfferRT;

public interface IDexRTPriceUpdateListener {
    void onPriceUpdate(String pair, DexOfferRT dexOfferRT);
}
