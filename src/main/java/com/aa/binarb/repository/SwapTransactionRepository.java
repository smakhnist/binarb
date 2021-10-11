package com.aa.binarb.repository;



import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.exception.ObjectNotFoundException;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SwapTransactionRepository extends MongoRepository<SwapTransaction, String> {
    List<SwapTransaction> findByPositionIdIn(List<String> positionIds);
    default SwapTransaction getById(String id) {
        return findById(id).orElseThrow(() -> new ObjectNotFoundException(String.format("SwapTransaction with id '%s' does not exists", id)));
    }
    List<SwapTransaction> findByStatus(TransactionStatus transactionStatus);
}
