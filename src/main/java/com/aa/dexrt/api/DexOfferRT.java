package com.aa.dexrt.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
public class DexOfferRT implements RTMessage {
    public static final String QUOTE_MESSAGE_TYPE = "quote";

    @JsonProperty("messageType")
    private String messageType;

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
