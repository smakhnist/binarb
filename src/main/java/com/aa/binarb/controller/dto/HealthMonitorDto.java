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

    private Map<String, Double> currentDiffPercent;
    private Map<String, Double> currentPositiveDiffPercent;

    private Map<String, Long> currentTimeLagSeconds;
}
