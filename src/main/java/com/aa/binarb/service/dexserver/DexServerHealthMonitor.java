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


    public void resetTimingStatistics(){
        maxDexServerIterationTime.set(0);
        currentDexServerIterationTime.set(0);
        avgDexServerIterationTime.reset();
    }
}