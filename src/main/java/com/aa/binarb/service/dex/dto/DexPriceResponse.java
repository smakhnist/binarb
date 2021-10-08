package com.aa.binarb.service.dex.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class DexPriceResponse {
    Double price;
    String error;
    String reason;
    String version;
}
