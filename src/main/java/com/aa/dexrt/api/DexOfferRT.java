package com.aa.dexrt.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@ToString
public class DexOfferRT extends RTMessage {

    @JsonProperty(value = "pair")
    private String pair;

    @JsonProperty(value = "dex")
    private String dex;

    @JsonProperty(value = "bid")
    private Double bid;

    @JsonProperty(value = "ask")
    private Double ask;

    @JsonProperty(value = "bid_path")
    private List<String> bidPath;

    @JsonProperty(value = "ask_path")
    private List<String> askPath;

    @JsonProperty(value = "amount")
    private double amount;

    @JsonProperty(value = "time")
    private long time;
}
