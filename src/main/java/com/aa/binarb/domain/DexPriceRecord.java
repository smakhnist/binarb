package com.aa.binarb.domain;

import com.aa.dexrt.api.DexOfferLevel;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DexPriceRecord {
    private Date time;
    @JsonProperty(value = "bid_levels")
    private Map<Double, DexOfferLevel> bidLevels;

    @JsonProperty(value = "ask_levels")
    private Map<Double, DexOfferLevel> askLevels;

    @JsonProperty(value="latest_change_block_number")
    private Long latestChangeBlockNumber;
}
