package com.aa.binarb.service.dexserver;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.aa.binarb.util.AtomicAverage;
import lombok.Getter;
import org.springframework.stereotype.Component;

@Component
@Getter
public class DexServerHealthMonitor {
    // engine iterations
    private final AtomicLong maxDexServerIterationTime = new AtomicLong();
    private final AtomicLong currentDexServerIterationTime = new AtomicLong();
    private final AtomicAverage avgDexServerIterationTime = new AtomicAverage();

    private final AtomicLong currentDexPriceAPICallTime = new AtomicLong();
    private final AtomicLong maxDexPriceAPICallTime = new AtomicLong();
    private final AtomicAverage avgDexPriceAPICallTime = new AtomicAverage();


    // price api call
    private final AtomicInteger maxDexPriceAPISynchronousCallsAmount = new AtomicInteger();
    private final AtomicInteger currentDexPriceAPISynchronousCallsAmount = new AtomicInteger();
    private final AtomicAverage avgDexPriceAPISynchronousCallsAmount = new AtomicAverage();

    private final AtomicInteger errorResponseAmount = new AtomicInteger();

    public void resetTimingStatistics(){
        maxDexServerIterationTime.set(0);
        currentDexServerIterationTime.set(0);
        avgDexServerIterationTime.reset();

        maxDexPriceAPISynchronousCallsAmount.set(0);
        currentDexPriceAPISynchronousCallsAmount.set(0);
        avgDexPriceAPISynchronousCallsAmount.reset();

        currentDexPriceAPICallTime.set(0);
        maxDexPriceAPICallTime.set(0);
        avgDexPriceAPICallTime.reset();

        errorResponseAmount.set(0);
    }
}