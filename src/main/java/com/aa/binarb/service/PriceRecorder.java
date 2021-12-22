package com.aa.binarb.service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import com.aa.binarb.domain.PriceRecord;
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
    private final Map<String, PriceRecord> lastPrices = new HashMap<>();
    private final Executor executor = Executors.newSingleThreadExecutor();

    public void save(String instrument, PriceRecord priceRecord) {
        // saving price record asynchronously
        if (priceRecord.hasChanged(lastPrices.get(instrument))) {
            executor.execute(() -> mongoTemplate.save(priceRecord, collectionName(instrument)));
        }
        lastPrices.put(instrument, priceRecord);
    }

    public PriceRecord getLatest(String instrument) {
        return lastPrices.get(instrument);
    }

    private String collectionName(String instrument) {
        return COLLECTION_NAME_PREFIX + instrument;
    }
}
