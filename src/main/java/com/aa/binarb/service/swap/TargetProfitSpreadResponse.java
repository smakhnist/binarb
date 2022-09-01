package com.aa.binarb.service.swap;

import com.aa.dexrt.api.IDexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;

import java.util.List;

@AllArgsConstructor
@Data
public class TargetProfitSpreadResponse {
    double targetProfitPercent;
    double inOutSpreadPercent;
    IDexOfferLevel bestLevel;
    double bestLevelUsdPnL;
    boolean multidex;
    Double diffBetweenStraightAndMultidex;
    List<String> entryDexes;
}
