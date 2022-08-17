package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;

public interface BinarbExecutionManager {
    CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument);

    boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, CheckEntryPositionResponse checkEntryPositionResponse);

    void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument);
}
