package com.aa.binarb.service.binance.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Data
@NoArgsConstructor
@ToString
public class ExchangeInfoObject {
    List<ExchangeInfoSymbolObject> symbols;
}
