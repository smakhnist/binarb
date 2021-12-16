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

    // for binance_exit
    private String binanceBaseCoinTokenId;
    private String binanceQuoteCoinTokenId; // quote currency {BTC, ETH, USDT, BUSD, BNB} token Id

    // for 'dex_arbitrage' only!
    private String benchmarkDexTokenId;

    private static final Set<String> SUPPORTED_QUOTE_CURRENCIES = Set.of("BNB", "BUSD", "USDT", "BTC", "ETH");

    @JsonIgnore
    public String getQuoteCurrency() {
        return getQuoteCurrency(pair);
    }

    public static String getQuoteCurrency(String pair){
        for (String quoteCurrency : SUPPORTED_QUOTE_CURRENCIES) {
            if (pair.endsWith(quoteCurrency)) {
                return quoteCurrency;
            }
        }
        throw new IllegalArgumentException(String.format("Unsupported quote currency for pair %s", pair));
    }
}
