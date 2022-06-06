package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;

public interface IFeedListener {
    void onPriceRecord(Instrument instrument, PriceRecord priceRecord, double sizeMultiplier);
}
