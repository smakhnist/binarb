package com.aa.binarb.service.support;

import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.util.CurrMaxAvg;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Component
@Getter
public class HealthMonitor {
    // current diffPercent
    private final Map<InstrumentKey, Double> currentDiffPercent = new HashMap<>();

    private final Map<InstrumentKey, Double> currentOppositeDiffPercent = new HashMap<>();

    private final AtomicLong lastDexRTUpdateTime = new AtomicLong();

    private final CurrMaxAvg quoteProcessingTime = new CurrMaxAvg();
    private final CurrMaxAvg binarbProcessorPoolQueueSize = new CurrMaxAvg();

    private final CurrMaxAvg priceRecorderQueueSize = new CurrMaxAvg();

    public void reset(){
        currentDiffPercent.clear();
        currentOppositeDiffPercent.clear();
        binarbProcessorPoolQueueSize.reset();
        quoteProcessingTime.reset();
        priceRecorderQueueSize.reset();
    }
}