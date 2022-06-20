package com.aa.binarb.spring.property;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface PropertyRepository extends MongoRepository<Property, String> {
    Optional<Property> findOneByKey(String key);
}
