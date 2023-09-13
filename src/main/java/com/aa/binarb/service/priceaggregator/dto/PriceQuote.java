package com.aa.binarb.service.priceaggregator.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class PriceQuote {
    long time;
    long localTime;
    double bid;
    double ask;
    double bidSize;
    double askSize;
}
