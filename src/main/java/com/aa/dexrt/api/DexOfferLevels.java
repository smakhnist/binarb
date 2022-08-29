package com.aa.dexrt.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.Map;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@ToString
public class DexOfferLevels {
    @JsonProperty(value = "bid_levels")
    private Map<Double, IDexOfferLevel> bidLevels;

    @JsonProperty(value = "ask_levels")
    private Map<Double, IDexOfferLevel> askLevels;
}
