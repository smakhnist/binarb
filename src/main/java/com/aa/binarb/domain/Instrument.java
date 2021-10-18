package com.aa.binarb.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.springframework.data.annotation.Id;

@Data
public class Instrument {
    @Id
    private String id;

    private String pair;

    private String primaryDexTokenId;
    private String benchmarkDexTokenId; // for dex vs dex

    @JsonIgnore
    public String getQuoteCurrency() {
        if (pair.endsWith("BNB")) {
            return "BNB";
        } else if (pair.endsWith("BUSD") || pair.endsWith("USDT")) {
            return "BUSD";
        } else {
            throw new IllegalStateException(String.format("Unsupported quote currency for pair %s", pair));
        }
    }
}
