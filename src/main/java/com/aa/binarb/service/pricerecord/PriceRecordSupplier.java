package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;

public interface PriceRecordSupplier {
    PriceRecord buildPriceRecord(Instrument instrument, Long lastSignalTime);

    void adjustOnEntrySignal(PriceRecord priceRecord, Instrument instrument);
}
