package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;

import java.util.List;

public interface PriceRecordSupplier {
    PriceRecord buildPriceRecord(Instrument instrument, double size);

    void start(List<Instrument> instruments);

    void stop();

    boolean isRunning();

    void addFeedListener(IFeedListener feedListener);

    @Deprecated
    void onEntrySignal(PriceRecord priceRecord, Instrument instrument);
}
