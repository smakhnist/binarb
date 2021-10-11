package com.aa.binarb.repository;


import java.util.List;

import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.exception.ObjectNotFoundException;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SwapPositionRepository extends MongoRepository<SwapPosition, String> {
    default SwapPosition getById(String id) {
        return findById(id).orElseThrow(() -> new ObjectNotFoundException(String.format("SwapPosition with id '%s' does not exists", id)));
    }

    int deleteByIdIn(List<String> ids);
}
