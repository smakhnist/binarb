package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;

public interface BinarbExecutionManager {
    boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument, double multiplier);

    boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, double sizeMultiplier);

    void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument);
}
