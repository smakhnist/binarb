package com.aa.binarb.repository;

import com.aa.binarb.domain.Instrument;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface InstrumentRepository extends MongoRepository<Instrument, String> {

}
