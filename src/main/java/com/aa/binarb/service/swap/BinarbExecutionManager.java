package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;

public interface BinarbExecutionManager {
    boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument);

    boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord);

    void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument);
}
