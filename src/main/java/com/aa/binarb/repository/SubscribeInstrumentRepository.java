package com.aa.binarb.repository;


import com.aa.binarb.service.instruments.SubscribeInstrument;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SubscribeInstrumentRepository extends MongoRepository<SubscribeInstrument, String> {
}
