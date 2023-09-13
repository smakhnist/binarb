package com.aa.binarb.service.swap;

import com.aa.dexrt.api.DexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@AllArgsConstructor
@Data
public class TargetProfitSpreadResponse {
    public double targetProfitPercent;
    public double inOutSpreadPercent;
    public DexOfferLevel bestLevel;
    public double bestMultiplier;
    public double bestLevelUsdPnL;
    public boolean multidex;
    public Double diffBetweenStraightAndMultidex;
    public List<String> entryDexes;
}
