package com.aa.binarb.service.binance.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Data
@NoArgsConstructor
@ToString
public class ExchangeInfoSymbolObject {
    String symbol;
    Boolean isMarginTradingAllowed;
    int baseAssetPrecision;
    int quoteAssetPrecision;
    List<OrderType> orderTypes;
}
