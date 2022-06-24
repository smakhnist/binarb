package com.aa.binarb.controller.dto;

import com.aa.binarb.util.CurrMaxAvg;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Date;
import java.util.Map;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class HealthMonitorDto {
    private CurrMaxAvgDto quoteProcessingTime;
    private CurrMaxAvgDto binarbProcessorPoolQueueSize;
    private Date lastDexRTUpdateTime;

    private Map<String, Double> currentDiffPercent;
    private Map<String, Double> currentPositiveDiffPercent;
    private Map<String, Long> currentTimeLagSeconds;
    private CurrMaxAvgDto priceRecorderQueueSize;
}
