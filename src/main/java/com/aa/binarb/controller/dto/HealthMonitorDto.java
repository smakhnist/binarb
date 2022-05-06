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
    private long maxBinanceQuotesCallTime;
    private long currentBinanceQuotesCallTime;
    private int avgBinanceQuotesCallTime;

    // engine iterations
    private long maxBinanceProcessingTime;
    private long currentBinanceProcessingTime;
    private long avgBinanceProcessingTime;


    private Map<String, Double> currentDiffPercent;
    private Map<String, Double> currentPositiveDiffPercent;


    private Map<String, Long> currentTimeLagSeconds;
    private Map<String, Double> currentPositiveOppositeDiffPercent;

    private Date lastDexPriceServiceUpdateTime;
}
