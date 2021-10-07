package com.aa.binarb.service;

import com.aa.binarb.domain.PriceRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PriceRecordsManager {
    private static final String COLLECTION_NAME_PREFIX = "RECORDS_";
    private final MongoTemplate mongoTemplate;
    private final Map<String, PriceRecord> lastPrices = new HashMap<>();

    public void save(String instrument, PriceRecord priceRecord) {
        lastPrices.put(instrument, priceRecord);
        mongoTemplate.save(priceRecord, collectionName(instrument));
    }

    public PriceRecord getLatest(String instrument) {
        return lastPrices.get(instrument);
    }

    private String collectionName(String instrument) {
        return COLLECTION_NAME_PREFIX + instrument;
    }
}
