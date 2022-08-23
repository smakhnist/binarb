package com.aa.binarb.service.swap;

import com.aa.binarb.domain.IDexOfferLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@AllArgsConstructor
@Getter
@Builder
public class TargetProfitSpreadResponse {
    double targetProfitPercent;
    double inOutSpreadPercent;
    IDexOfferLevel bestLevel;
    double bestLevelUsdPnL;
    boolean multidex;
}
