package com.aa.binarb.service.support;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.util.AtomicAverage;
import com.aa.binarb.util.CurrMaxAvg;
import lombok.Getter;
import org.springframework.stereotype.Component;

@Component
@Getter
public class HealthMonitor {
    // current diffPercent
    private final Map<InstrumentKey, Double> currentDiffPercent = new HashMap<>();

    private final Map<InstrumentKey, Double> currentOppositeDiffPercent = new HashMap<>();

    private final AtomicLong lastDexRTUpdateTime = new AtomicLong();

    public void resetTimingStatistics(){

    }
}