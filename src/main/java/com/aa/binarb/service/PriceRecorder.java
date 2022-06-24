package com.aa.binarb.service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;

import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.ThreadUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PriceRecorder {
    private static final String COLLECTION_NAME_PREFIX = "RECORDS_";
    private final MongoTemplate mongoTemplate;
    @Getter
    private final Map<InstrumentKey, PriceRecord> lastPrices = new HashMap<>();
    private final ThreadPoolExecutor executor = ThreadUtil.newSingleThreadExecutorExposed();
    private final HealthMonitor healthMonitor;

    @ReloadableValue("${binarb.disable.price.recorder.flag}")
    private boolean DISABLE_PRICE_RECORDER_FLAG;

    private double maxMultiplier = 0;

    public void save(InstrumentKey instrumentKey, PriceRecord priceRecord, double sizeMultiplier) {
        // save only max multiplier
        if (sizeMultiplier >= maxMultiplier) {
            lastPrices.put(instrumentKey, priceRecord);

            if (!DISABLE_PRICE_RECORDER_FLAG) {
                maxMultiplier = sizeMultiplier;

                // saving price record asynchronously
                if (priceRecord.hasChanged(lastPrices.get(instrumentKey))) {
                    executor.execute(() -> mongoTemplate.save(priceRecord, collectionName(instrumentKey)));
                    healthMonitor.getPriceRecorderQueueSize().add(executor.getQueue().size());
                }
            }
        }
    }

    public PriceRecord getLatest(InstrumentKey instrumentKey) {
        return lastPrices.get(instrumentKey);
    }

    private String collectionName(InstrumentKey instrumentKey) {
        return COLLECTION_NAME_PREFIX + instrumentKey.toString();
    }
}
