package com.aa.binarb.service.databank;

import com.aa.binarb.service.databank.dto.DatabankQuote;

public interface DatabankService {
    DatabankQuote lastQuote(String instrument);
    void subscribe(IDatabankPriceUpdateListener iDatabankPriceUpdateListener);
    void stop();
}

