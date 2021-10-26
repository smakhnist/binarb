package com.aa.binarb.service.support;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.aa.binarb.util.AtomicAverage;
import lombok.Getter;
import org.springframework.stereotype.Component;

@Component
@Getter
public class HealthMonitor {
    // engine iterations
    private final AtomicLong maxEngineIterationTime = new AtomicLong();
    private final AtomicLong currentEngineIterationTime = new AtomicLong();
    private final AtomicAverage avgEngineIterationTime = new AtomicAverage();

    // current diffPercent
    private final Map<String, Double> currentDiffPercent = new HashMap<>();

    // illiquid map with a date has been defined as illiquid
    private final Map<String, Long> illiquidInstruments = new HashMap<>();

    public void resetTimingStatistics(){
        maxEngineIterationTime.set(0);
        currentEngineIterationTime.set(0);
        avgEngineIterationTime.reset();
    }
}