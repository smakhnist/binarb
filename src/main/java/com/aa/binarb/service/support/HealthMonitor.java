package com.aa.binarb.service.support;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.util.AtomicAverage;
import lombok.Getter;
import org.springframework.stereotype.Component;

@Component
@Getter
public class HealthMonitor {
    private final AtomicLong maxBinanceQuotesCallTime = new AtomicLong();
    private final AtomicLong currentBinanceQuotesCallTime = new AtomicLong();
    private final AtomicAverage avgBinanceQuotesCallTime = new AtomicAverage();

    // binance iterations
    private final AtomicLong maxBinanceProcessingTime = new AtomicLong();
    private final AtomicLong currentBinanceProcessingTime = new AtomicLong();
    private final AtomicAverage avgBinanceProcessingTime = new AtomicAverage();

    private final AtomicLong maxDexQuotesCallTime = new AtomicLong();
    private final AtomicLong currentDexQuotesCallTime = new AtomicLong();
    private final AtomicAverage avgDexQuotesCallTime = new AtomicAverage();

    // current diffPercent
    private final Map<InstrumentKey, Double> currentDiffPercent = new HashMap<>();

    private final Map<InstrumentKey, Double> currentOppositeDiffPercent = new HashMap<>();

    private final AtomicLong lastDexPriceServiceUpdateTime = new AtomicLong();

    public void resetTimingStatistics(){
        maxBinanceQuotesCallTime.set(0);
        currentBinanceQuotesCallTime.set(0);
        avgBinanceQuotesCallTime.reset();

        maxBinanceProcessingTime.set(0);
        currentBinanceProcessingTime.set(0);
        avgBinanceProcessingTime.reset();

        maxDexQuotesCallTime.set(0);
        currentDexQuotesCallTime.set(0);
        avgDexQuotesCallTime.reset();
    }
}