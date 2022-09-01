package com.aa.dexrt.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.util.Map;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@ToString
public class DexOfferRT extends RTMessage {
    @JsonProperty(value = "pair")
    private String pair;

    @JsonProperty(value = "time")
    private long time;

    @JsonProperty(value = "bid_levels")
    private Map<Double, DexOfferLevel> bidLevels;

    @JsonProperty(value = "ask_levels")
    private Map<Double, DexOfferLevel> askLevels;

    @JsonProperty(value = "departure_time")
    @Setter
    private long departureTime;

    @JsonProperty(value="latest_change_block_number")
    private Long latestChangeBlockNumber;
}
