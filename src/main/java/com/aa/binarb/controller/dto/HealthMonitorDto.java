package com.aa.binarb.controller.dto;

import java.util.Date;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.aa.binarb.util.AtomicAverage;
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
    private long avgBinanceQuotesCallTime;

    // binance process iterations
    private long maxBinanceProcessingTime;
    private long currentBinanceProcessingTime;
    private long avgBinanceProcessingTime;

    private long maxDexQuotesCallTime;
    private long currentDexQuotesCallTime;
    private long avgDexQuotesCallTime;

    private Map<String, Double> currentDiffPercent;
    private Map<String, Double> currentPositiveDiffPercent;


    private Map<String, Long> currentTimeLagSeconds;

    private Date lastDexPriceServiceUpdateTime;
}
