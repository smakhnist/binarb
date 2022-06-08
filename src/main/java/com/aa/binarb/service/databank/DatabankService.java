package com.aa.binarb.service.databank;

import java.util.List;
import java.util.Map;

import com.aa.binarb.service.databank.dto.DatabankQuote;

public interface DatabankService {
    DatabankQuote lastQuote(String instrument);
    void subscribe(IDatabankPriceUpdateListener iDatabankPriceUpdateListener);
    void stop();
}

