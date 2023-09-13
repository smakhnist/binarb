package com.aa.binarb.service.priceaggregator;

import com.aa.binarb.domain.Exchange;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;

public interface IPriceAggregatorUpdateListener {
    void onPriceUpdate(String pair, Exchange exchange, PriceQuote databankQuote);
}
