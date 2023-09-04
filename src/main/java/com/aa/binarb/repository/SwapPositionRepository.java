package com.aa.binarb.repository;


import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.exception.ObjectNotFoundException;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SwapPositionRepository extends MongoRepository<SwapPosition, String>, SwapPositionCustomRepository {
    default SwapPosition getById(String id) {
        return findById(id).orElseThrow(() -> new ObjectNotFoundException(String.format("SwapPosition with id '%s' does not exists", id)));
    }

    void deleteById(String id);
}
