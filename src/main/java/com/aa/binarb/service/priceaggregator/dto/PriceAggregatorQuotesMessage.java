package com.aa.binarb.service.priceaggregator.dto;

import com.aa.binarb.domain.Exchange;
import lombok.Data;

@Data
public class PriceAggregatorQuotesMessage extends PriceAggregatorMessage {
    PriceQuote data;
    String symbol;
    String exchange;
    long departureTime;
}
