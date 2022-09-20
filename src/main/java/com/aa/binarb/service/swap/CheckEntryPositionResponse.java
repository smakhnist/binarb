package com.aa.binarb.service.swap;

import com.aa.dexrt.api.DexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@AllArgsConstructor
@Getter
@Builder
public class CheckEntryPositionResponse {
    private boolean response;
    private DexOfferLevel bestDexEntryLevel;
    private Double expectedGrossPnlPercent;
    private Double multiplier;
    private boolean multidex;
    private Double diffBetweenStraigtAndMultidex;
    private Double projectedGrossPnlUsd;
    private Double inOutSpreadPercent;
    private Double slippage;
    private Double gasPrice;
    private List<String> entryDexes;

    public static CheckEntryPositionResponse noEntry(double expectedGrossPnlPercent){
        return CheckEntryPositionResponse.builder()
                .expectedGrossPnlPercent(expectedGrossPnlPercent)
                .response(false).build();
    }
}
