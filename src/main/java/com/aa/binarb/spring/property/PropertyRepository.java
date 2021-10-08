package com.aa.binarb.spring.property;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface PropertyRepository extends MongoRepository<Property, String> {
    Optional<Property> findOneByKey(String key);
}
