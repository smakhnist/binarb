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

    // current diffPercent
    private final Map<String, Double> currentDiffPercent = new HashMap<>();

    public void resetTimingStatistics(){
    }
}