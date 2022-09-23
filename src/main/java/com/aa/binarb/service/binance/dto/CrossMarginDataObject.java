package com.aa.binarb.service.binance.dto;


import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Data
@NoArgsConstructor
@ToString
public class CrossMarginDataObject {
    int vipLevel;
    String coin;
    boolean transferIn;
    boolean borrowable;
    double dailyInterest;
    double yearlyInterest;
    double borrowLimit;
    List<String> marginablePairs;
}
