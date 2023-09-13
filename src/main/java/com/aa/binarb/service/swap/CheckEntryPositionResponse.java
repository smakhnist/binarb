package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Exchange;
import com.aa.dexrt.api.DexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@AllArgsConstructor
@Getter
@Setter
@Builder
public class CheckEntryPositionResponse {
    private boolean response;
    private DexOfferLevel bestDexEntryLevel;
    private Exchange benchmarkExchange;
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
                .projectedGrossPnlUsd(0.0)
                .response(false).build();
    }
}
