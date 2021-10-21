package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.dexserver.api.SubscribedCallback;

import java.util.List;

public interface PriceRecordSupplier {
    PriceRecord buildPriceRecord(Instrument instrument, Long lastSignalTime);

    void onStart(List<Instrument> instruments);

    void onStop();

    void onEntrySignal(PriceRecord priceRecord, Instrument instrument);

    void subscribeInstruments(List<Instrument> instruments);

    void unsubscribeInstruments(List<Instrument> instruments);

    boolean isReady(Instrument instrument, boolean isAsk);


}
