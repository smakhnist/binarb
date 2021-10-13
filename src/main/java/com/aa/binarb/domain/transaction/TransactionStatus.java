package com.aa.binarb.domain.transaction;

import java.util.Arrays;
import java.util.List;

public enum TransactionStatus {
    CREATED,
    PENDING,
    IN_PROGRESS,
    FINISHED,
    ERROR,
    INTERNAL_ERROR;
    public static final List<TransactionStatus> ERROR_STATUSES = Arrays.asList(ERROR, INTERNAL_ERROR);

    public boolean isAccomplished(){
        return Arrays.asList(FINISHED, ERROR, INTERNAL_ERROR).contains(this);
    }

    public boolean isError() {
        return ERROR_STATUSES.contains(this);
    }
}
