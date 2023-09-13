package com.aa.binarb.service.swap.strategies;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;

public interface BinarbStrategy {
    CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument);

    boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, CheckEntryPositionResponse checkEntryPositionResponse);

    void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument);

    StrategyType getStrategyType();

    boolean isAllowPair(String pair);
}
