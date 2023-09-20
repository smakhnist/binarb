package com.aa.binarb.service.support;

import com.aa.binarb.domain.Exchange;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.util.CurrMaxAvg;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Component
@Getter
public class HealthMonitor {
    private final Map<String, PriceRecord> lastPrices = new HashMap<>();

    // current diffPercent
    private final Map<String, Double> currentDiffPercent = new HashMap<>();

    private final CurrMaxAvg multiDexRequestCallTime = new CurrMaxAvg();

    private final CurrMaxAvg dexArbRequestCallTime = new CurrMaxAvg();

    private final CurrMaxAvg dexArbCallsPerBlock = new CurrMaxAvg();
    private final CurrMaxAvg dexRTPricesDiffSeconds = new CurrMaxAvg();

    private final AtomicLong lastDexRTUpdateTime = new AtomicLong();

    private final Map<Exchange, AtomicLong> lastPriceAggregatorUpdateTimes = new HashMap<>();

    public void reset(){
        currentDiffPercent.clear();

        multiDexRequestCallTime.reset();

        dexArbRequestCallTime.reset();

        dexArbCallsPerBlock.reset();

        lastPriceAggregatorUpdateTimes.clear();;
    }
}