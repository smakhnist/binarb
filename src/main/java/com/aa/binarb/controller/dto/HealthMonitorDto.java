package com.aa.binarb.controller.dto;

import java.util.Date;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class HealthMonitorDto {
    private CurrMaxAvgDto binanceQuotesCallTime;

    // binance process iterations
    private CurrMaxAvgDto binanceProcessingTime;

    private CurrMaxAvgDto dexQuotesCallTime;
    private CurrMaxAvgDto dexQuotesCallTotalTime;
    private CurrMaxAvgDto dexQuotesPoolQueueSize;

    private Map<String, Double> currentDiffPercent;
    private Map<String, Double> currentPositiveDiffPercent;


    private Map<String, Long> currentTimeLagSeconds;

    private Date lastDexPriceServiceUpdateTime;
}
