package com.aa.binarb.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Deprecated // after migration to dexrt
public class DexServerHealthMonitorDto {
    private Long maxDexServerIterationTime;
    private Long currentDexServerIterationTime;
    private Double avgDexServerIterationTime;

    private Integer maxDexPriceAPISynchronousCallsAmount;
    private Integer currentDexPriceAPISynchronousCallsAmount ;
    private Double avgDexPriceAPISynchronousCallsAmount;

    private Long currentDexPriceAPICallTime;
    private Long maxDexPriceAPICallTime;
    private Double avgDexPriceAPICallTime;

    private Integer errorResponseAmount;
}
