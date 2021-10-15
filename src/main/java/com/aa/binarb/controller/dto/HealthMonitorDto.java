package com.aa.binarb.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


import java.util.Map;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class HealthMonitorDto {
    private Long maxEngineIterationTime;
    private Long currentEngineIterationTime;
    private Double avgEngineIterationTime;

    private Integer maxDexPriceAPISynchronousCallsAmount;
    private Integer currentDexPriceAPISynchronousCallsAmount ;
    private Double avgDexPriceAPISynchronousCallsAmount;

    private Long currentDexPriceAPICallTime;
    private Long maxDexPriceAPICallTime;
    private Double avgDexPriceAPICallTime;

    private Long currentPriceRefreshMillis;
    private Long maxPriceRefreshMillis ;
    private Double avgPriceRefreshMillis;

    private Map<String, Double> currentDiffPercent;

    private Map<String, Long> illiquidInstruments;
}
