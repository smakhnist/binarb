package com.aa.binarb.service.swap;

import com.aa.dexrt.api.IDexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@AllArgsConstructor
@Getter
@Builder
public class CheckEntryPositionResponse {
    private boolean response;
    private IDexOfferLevel bestDexEntryLevel;
    private Double expectedGrossPnlPercent;
    private Double multiplier;
    private boolean multidex;
    private double diffBetweenStraigtAndMultidex;
    private Double projectedGrossPnlUsd;
    private Double inOutSpreadPercent;

    public static CheckEntryPositionResponse noEntry(double expectedGrossPnlPercent){
        return CheckEntryPositionResponse.builder()
                .expectedGrossPnlPercent(expectedGrossPnlPercent)
                .response(false).build();
    }
}
