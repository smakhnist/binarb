package com.aa.dexrt.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Builder
public class DexOfferRT {

    @JsonProperty(value = "pair")
    private String pair;

    @JsonProperty(value = "bid")
    private Double bid;

    @JsonProperty(value = "ask")
    private Double ask;

    @JsonProperty(value = "amount")
    private double amount;

    @JsonProperty(value = "time")
    private long time;
}
