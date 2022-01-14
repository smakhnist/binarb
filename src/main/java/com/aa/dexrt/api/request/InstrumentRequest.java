package com.aa.dexrt.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class InstrumentRequest {
    @JsonProperty(value = "pair", required = true)
    private String pair;

    @JsonProperty(value = "tokenId", required = true)
    private String tokenId;

    @JsonProperty(value = "quoteCurrencyTokenId", required = true)
    private String quoteCurrencyTokenId;

    @JsonProperty(value = "amount", required = true)
    private double amount;

    @JsonProperty(value = "dex", required = true)
    private String dex;

    @JsonProperty(value = "dexTokenId", required = true)
    private String dexTokenId;
}
