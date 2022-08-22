package com.aa.dexrt.api;

import com.aa.binarb.domain.IDexOfferLevel;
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
public class DexOfferLevel implements IDexOfferLevel {
    @JsonProperty(value = "amount")
    private double amount;
    @JsonProperty(value = "bid")
    private double bid;
    @JsonProperty(value = "ask")
    private double ask;

    @JsonProperty(value = "ask_path")
    private List<String> askPath;

    @JsonProperty(value = "bid_path")
    private List<String> bidPath;
}
