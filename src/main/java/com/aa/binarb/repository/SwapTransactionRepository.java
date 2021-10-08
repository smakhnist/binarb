package com.aa.binarb.repository;



import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.domain.TransactionStatus;
import com.aa.binarb.exception.ObjectNotFoundException;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SwapTransactionRepository extends MongoRepository<SwapTransaction, String> {
    List<SwapTransaction> findByPositionIdIn(List<String> positionIds);
    SwapTransaction findOneById(String id);
    List<SwapTransaction> findByStatus(TransactionStatus transactionStatus);
}
