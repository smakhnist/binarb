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
    private final CurrMaxAvg binanceQuotesCallTime = new CurrMaxAvg();
    private final CurrMaxAvg binanceProcessingTime = new CurrMaxAvg();

    private final CurrMaxAvg dexQuotesCallTime = new CurrMaxAvg();
    private final CurrMaxAvg dexQuotesCallTotalTime = new CurrMaxAvg();
    private final CurrMaxAvg dexQuotesPoolQueueSize = new CurrMaxAvg();

    // current diffPercent
    private final Map<InstrumentKey, Double> currentDiffPercent = new HashMap<>();

    private final Map<InstrumentKey, Double> currentOppositeDiffPercent = new HashMap<>();

    private final AtomicLong lastDexPriceServiceUpdateTime = new AtomicLong();

    public void resetTimingStatistics(){
        binanceQuotesCallTime.reset();
        binanceProcessingTime.reset();

        dexQuotesCallTime.reset();
    }
}