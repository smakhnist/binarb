package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import org.springframework.lang.Nullable;

public interface BinarbExecutionManager {
    boolean checkEntryPosition(PriceRecord priceRecord);
    boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);
    SwapPosition openPosition(Instrument instrument, double askPriceEntryFloor);
    void closePosition(SwapPosition position, @Nullable Double bidPriceExitFloor);
}
