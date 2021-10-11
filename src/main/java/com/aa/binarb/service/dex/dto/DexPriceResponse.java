package com.aa.binarb.service.dex.dto;

import java.util.Date;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class DexPriceResponse {
    Double price;
    Date proxyResponseTime;
    Date apiResponseTime;
    Date requestTime;
    boolean isCache;
    String error;
    String reason;
    String version;
}
