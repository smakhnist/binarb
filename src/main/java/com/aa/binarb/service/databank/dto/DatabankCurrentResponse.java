package com.aa.binarb.service.databank.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class DatabankCurrentResponse {
    DatabankQuote quote;
    DatabankTrade lastTrade;
}

