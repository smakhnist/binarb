package com.aa.binarb.domain.transaction;

public interface TransactionReceiptApiResponse {
    TransactionReceiptStatus getStatus();

    enum TransactionReceiptStatus {
        FINISHED,
        ERROR,
        NOT_AVAILABLE // probably to indicate transaction is in progress and no status yet
    }
}
