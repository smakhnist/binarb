package com.aa.binarb.repository;



import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface SwapTransactionRepository extends MongoRepository<SwapTransaction, String> {
    List<SwapTransaction> findByPositionIdIn(List<String> positionIds);
    List<SwapTransaction> findByStatus(TransactionStatus transactionStatus);
}
