package com.aa.binarb.service.dex.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class DexPriceResponse {
    private Double bidPrice;
    private Double askPrice;
    private double amount;
    private long requestTime;
    private long apiResponseTime;
    private String error;
    private String reason;
    private String version;
}
