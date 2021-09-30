package com.aa.binarb.repository;



import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.domain.TransactionStatus;
import com.aa.binarb.exception.ObjectNotFoundException;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SwapTransactionRepository extends MongoRepository<SwapTransaction, String> {
    Optional<SwapTransaction> findByIdAndStatus(String id, TransactionStatus transactionStatus);

    default SwapTransaction getById(String id) {
        return findById(id).orElseThrow(() -> new ObjectNotFoundException(String.format("Transaction with id '%s' does not exists", id)));
    }

    List<SwapTransaction> findByPositionId(String positionId);

    List<SwapTransaction> findByPositionIdIn(List<String> positionIds);

    List<SwapTransaction> findByStatus(TransactionStatus transactionStatus);

    int deleteByPositionIdIn(List<String> positionIds);
}
