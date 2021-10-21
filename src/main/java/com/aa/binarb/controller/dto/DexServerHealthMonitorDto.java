package com.aa.binarb.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Map;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class DexServerHealthMonitorDto {
    private Long maxDexServerIterationTime;
    private Long currentDexServerIterationTime;
    private Double avgDexServerEngineIterationTime;

    private Integer maxDexPriceAPISynchronousCallsAmount;
    private Integer currentDexPriceAPISynchronousCallsAmount ;
    private Double avgDexPriceAPISynchronousCallsAmount;

    private Long currentDexPriceAPICallTime;
    private Long maxDexPriceAPICallTime;
    private Double avgDexPriceAPICallTime;
}
