package com.aa.binarb.domain;

import java.util.Set;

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

    private static final Set<String> SUPPORTED_QUOTE_CURRENCIES = Set.of("BNB", "BUSD"); // later USDT, BTC, ETH

    @JsonIgnore
    public String getQuoteCurrency() {
        return getQuoteCurrency(pair);
    }

    public static String getQuoteCurrency(String pair){
        if (pair.endsWith("BNB")) {
            return "BNB";
        } else if (pair.endsWith("BUSD") || pair.endsWith("USDT")) {
            return "BUSD";
        } else {
            throw new IllegalStateException(String.format("Unsupported quote currency for pair %s", pair));
        }
    }
}
