package com.aa.binarb.service.support;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import lombok.Getter;
import org.springframework.stereotype.Component;

@Component
@Getter
public class HealthMonitor {
    private final AtomicLong maxEngineIterationTime = new AtomicLong();
    private final AtomicLong currentEngineIterationTime = new AtomicLong();

    private final AtomicInteger maxDexPriceAPISynchronousCallsAmount = new AtomicInteger();
    private final AtomicInteger currentDexPriceAPISynchronousCallsAmount = new AtomicInteger();
}