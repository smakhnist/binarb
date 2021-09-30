package com.aa.binarb.repository;

import java.util.Optional;

import com.aa.binarb.domain.properties.Property;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PropertyRepository extends MongoRepository<Property, String> {
    Optional<Property> findOneByKey(String key);
}
