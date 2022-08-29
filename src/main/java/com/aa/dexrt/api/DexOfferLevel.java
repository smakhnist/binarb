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
public class DexOfferLevel implements IDexOfferLevel {
    @JsonProperty(value = "amount")
    private double amount;
    @JsonProperty(value = "price")
    private double price;
    @JsonProperty(value = "dex")
    private String dex;
    @JsonProperty(value = "path")
    private List<String> path;

}
