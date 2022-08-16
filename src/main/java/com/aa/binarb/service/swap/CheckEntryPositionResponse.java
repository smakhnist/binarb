package com.aa.binarb.service.swap;

import com.aa.dexrt.api.DexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public class CheckEntryPositionResponse {
    private boolean response;
    private Double multiplier;
    private DexOfferLevel bestDexEntryLevel;

    public static CheckEntryPositionResponse noEntry(){
        return new CheckEntryPositionResponse(false, null, null);
    }
}
