package com.aa.binarb.service.databank;

import com.aa.binarb.service.databank.dto.DatabankQuote;

public interface IDatabankPriceUpdateListener {
    void onPriceUpdate(String pair, DatabankQuote databankQuote);
}
