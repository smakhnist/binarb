package com.aa.binarb.controller.dto;

import com.aa.binarb.domain.Exchange;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Date;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class HealthMonitorDto {
    private Date lastDexRTUpdateTime;
    private Map<String, Double> currentPositiveDiffPercent;
    private Map<String, Double> currentDiffPercent;
    private CurrMaxAvgDto multiDexRequestCallTime;
    private CurrMaxAvgDto dexArbRequestCallTime;
    private CurrMaxAvgDto dexArbCallsPerBlock;
    private Map<String, Long> currentTimeLagSeconds;
    private Map<String, Date> lastPriceAggregatorUpdateTimes;
    private CurrMaxAvgDto dexRTPricesDiffSeconds;
}
