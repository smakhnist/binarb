package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;

import java.util.List;

public interface PriceRecordSupplier {
    PriceRecord buildPriceRecord(Instrument instrument, double size);

    void start(List<Instrument> instruments);

    void stop();

    boolean isRunning();

    void addFeedListener(IFeedListener feedListener);

    void activateAllUpdatesMode(String s);

    void deactivateAllUpdatesMode(String s);
}
