package com.aa.binarb.service.blockchain.price.service;

import com.aa.binarb.domain.InstrumentKey;

public interface IPriceUpdateListener {
    void onPriceUpdate(InstrumentKey instrumentKey);
}
