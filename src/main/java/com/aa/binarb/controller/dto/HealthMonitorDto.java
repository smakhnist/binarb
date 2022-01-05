package com.aa.binarb.controller.dto;

import com.aa.binarb.util.AtomicAverage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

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
    private Map<String, Double> currentPositiveDiffSpreadPercent;

    private Map<String, Long> currentTimeLagSeconds;
}
