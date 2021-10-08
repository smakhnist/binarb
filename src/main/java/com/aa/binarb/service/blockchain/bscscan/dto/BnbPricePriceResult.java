package com.aa.binarb.service.blockchain.bscscan.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class BnbPricePriceResult {
    private String ethbtc;
    private String ethbtc_timestamp;
    private String ethusd;
    private String ethusd_timestamp;
}
