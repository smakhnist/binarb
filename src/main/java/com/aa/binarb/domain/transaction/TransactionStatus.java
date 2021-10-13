package com.aa.binarb.domain.transaction;

import java.util.Arrays;

public enum TransactionStatus {
    CREATED,
    PENDING,
    IN_PROGRESS,
    FINISHED,
    ERROR,
    INTERNAL_ERROR;

    public boolean isAccomplished(){
        return Arrays.asList(FINISHED, ERROR, INTERNAL_ERROR).contains(this);
    }

    public boolean isError() {
        return Arrays.asList(ERROR, INTERNAL_ERROR).contains(this);
    }
}
