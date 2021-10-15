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

    // price api call
    private final AtomicInteger maxDexPriceAPISynchronousCallsAmount = new AtomicInteger();
    private final AtomicInteger currentDexPriceAPISynchronousCallsAmount = new AtomicInteger();
    private final AtomicAverage avgDexPriceAPISynchronousCallsAmount = new AtomicAverage();

    private final AtomicLong currentDexPriceAPICallTime = new AtomicLong();
    private final AtomicLong maxDexPriceAPICallTime = new AtomicLong();
    private final AtomicAverage avgDexPriceAPICallTime = new AtomicAverage();

    // evaluate frequency of price refresh updates
    private final AtomicLong currentPriceRefreshMillis = new AtomicLong();
    private final AtomicLong maxPriceRefreshMillis = new AtomicLong();
    private final AtomicAverage avgPriceRefreshMillis = new AtomicAverage();

    // current diffPercent
    private final Map<String, Double> currentDiffPercent = new HashMap<>();

    // illiquid map with a date has been defined as illiquid
    private final Map<String, Long> illiquidInstruments = new HashMap<>();

    public void resetTimingStatistics(){
        maxEngineIterationTime.set(0);
        currentEngineIterationTime.set(0);
        avgEngineIterationTime.reset();

        maxDexPriceAPISynchronousCallsAmount.set(0);
        currentDexPriceAPISynchronousCallsAmount.set(0);
        avgDexPriceAPISynchronousCallsAmount.reset();

        currentDexPriceAPICallTime.set(0);
        maxDexPriceAPICallTime.set(0);
        avgDexPriceAPICallTime.reset();

        currentPriceRefreshMillis.set(0);
        maxPriceRefreshMillis.set(0);
        avgPriceRefreshMillis.reset();
    }
}