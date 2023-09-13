package com.aa.binarb.service.priceaggregator;

import com.aa.binarb.domain.Exchange;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;

import java.util.Map;

public interface PriceAggregatorService {
    Map<Exchange, PriceQuote> lastQuotes(String instrument);
    void subscribe(IPriceAggregatorUpdateListener iPriceAggregaorUpdateListener);
    void stop();
}

