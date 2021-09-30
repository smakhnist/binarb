package com.aa.binarb.service.bscscan.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class BnbPricePriceResponse {
    private String status;
    private String message;

    private BnbPricePriceResult result;
}
