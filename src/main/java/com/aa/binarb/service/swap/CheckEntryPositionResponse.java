package com.aa.binarb.service.swap;

import com.aa.dexrt.api.DexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@AllArgsConstructor
@Getter
@Builder
public class CheckEntryPositionResponse {
    private boolean response;
    private DexOfferLevel bestDexEntryLevel;
    private Double expectedGrossPnlPercent;
    private Double multiplier;
    private Double projectedGrossPnlUsd;
    private Double inOutSpreadPercent;

    // for audit
    private Double highestOfferDiff;

    public static CheckEntryPositionResponse noEntry(double higherOfferDiff){
        return CheckEntryPositionResponse.builder()
                .highestOfferDiff(higherOfferDiff)
                .response(false).build();
    }
}
