package com.aa.binarb.repository;

import java.util.List;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.exception.ObjectNotFoundException;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface InstrumentRepository extends MongoRepository<Instrument, String> {
    default Instrument getById(String id) {
        return findById(id).orElseThrow(() -> new ObjectNotFoundException(String.format("Instrument with id '%s' does not exists", id)));
    }

    List<Instrument> findByIdIn(List<String> ids);
}
