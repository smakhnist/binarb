package com.aa.binarb.service;

import com.aa.binarb.domain.PriceRecord;
import com.mongodb.MongoClientSettings;
import lombok.RequiredArgsConstructor;
import org.bson.codecs.configuration.CodecRegistry;
import org.bson.codecs.pojo.PojoCodecProvider;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import static com.mongodb.client.model.Sorts.descending;
import static com.mongodb.client.model.Sorts.orderBy;
import static org.bson.codecs.configuration.CodecRegistries.fromProviders;
import static org.bson.codecs.configuration.CodecRegistries.fromRegistries;

@Component
@RequiredArgsConstructor
public class PriceRecordsManager {
    private static final String COLLECTION_NAME_PREFIX = "RECORDS_";
    private final MongoTemplate mongoTemplate;

    public void save(String instrument, PriceRecord priceRecord) {
        mongoTemplate.save(priceRecord, collectionName(instrument));
    }

    public PriceRecord loadLatest(String instrument) {
        CodecRegistry pojoCodecRegistry = fromRegistries(MongoClientSettings.getDefaultCodecRegistry(),
                fromProviders(PojoCodecProvider.builder().automatic(true).build()));

        return mongoTemplate.getCollection(collectionName(instrument)).withCodecRegistry(pojoCodecRegistry).find(PriceRecord.class).sort(orderBy(descending("_id"))).first();
    }

    private String collectionName(String instrument) {
        return COLLECTION_NAME_PREFIX + instrument;
    }
}
