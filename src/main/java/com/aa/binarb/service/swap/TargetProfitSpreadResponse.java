package com.aa.binarb.service.swap;

import com.aa.dexrt.api.DexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@AllArgsConstructor
@Data
public class TargetProfitSpreadResponse {
    double targetProfitPercent;
    double inOutSpreadPercent;
    DexOfferLevel bestLevel;
    double bestMultiplier;
    double bestLevelUsdPnL;
    boolean multidex;
    Double diffBetweenStraightAndMultidex;
    List<String> entryDexes;
}
