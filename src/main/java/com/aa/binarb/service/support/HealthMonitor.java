package com.aa.binarb.service.support;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import lombok.Getter;
import org.springframework.stereotype.Component;

@Component
@Getter
public class HealthMonitor {
    // engine iterations
    private final AtomicLong maxEngineIterationTime = new AtomicLong();
    private final AtomicLong currentEngineIterationTime = new AtomicLong();

    // price api call
    private final AtomicInteger maxDexPriceAPISynchronousCallsAmount = new AtomicInteger();
    private final AtomicInteger currentDexPriceAPISynchronousCallsAmount = new AtomicInteger();
    private final AtomicLong currentDexPriceAPICallTime = new AtomicLong();
    private final AtomicLong maxDexPriceAPICallTime = new AtomicLong();
    // evaluate frequency of price refresh updates
    private final AtomicLong currentPriceRefreshMillis = new AtomicLong();
    private final AtomicLong maxPriceRefreshMillis = new AtomicLong();

    // current diffPercent
    private final Map<String, Double> currentDiffPercent = new HashMap<>();

    // illiquid map with a date has been defined as illiquid
    private final Map<String, Long> illiquidInstruments = new HashMap<>();
}