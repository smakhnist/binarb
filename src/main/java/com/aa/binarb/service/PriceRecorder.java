package com.aa.binarb.service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.spring.property.ReloadableValue;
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
    private final Executor executor = Executors.newSingleThreadExecutor();

    @ReloadableValue("${binarb.disable.price.recorder.flag}")
    private boolean DISABLE_PRICE_RECORDER_FLAG;

    private double maxMultiplier = 0;

    public void save(InstrumentKey instrumentKey, PriceRecord priceRecord, double sizeMultiplier) {
        if (DISABLE_PRICE_RECORDER_FLAG) {
            return;
        }
        // save only max multiplier
        if (sizeMultiplier >= maxMultiplier) {
            maxMultiplier = sizeMultiplier;

            // saving price record asynchronously
            if (priceRecord.hasChanged(lastPrices.get(instrumentKey))) {
                executor.execute(() -> mongoTemplate.save(priceRecord, collectionName(instrumentKey)));
            }
            lastPrices.put(instrumentKey, priceRecord);
        }
    }

    public PriceRecord getLatest(InstrumentKey instrumentKey) {
        return lastPrices.get(instrumentKey);
    }

    private String collectionName(InstrumentKey instrumentKey) {
        return COLLECTION_NAME_PREFIX + instrumentKey.toString();
    }
}
