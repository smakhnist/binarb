package com.aa.binarb.domain;

import java.util.Arrays;
import java.util.List;

public enum PositionStatus {
    SWAP_INITIALIZED,
    SWAP_ERROR,
    SWAP_PERFORMED,

    REVERSE_SWAP_INITIALIZED,
    REVERSE_SWAP_ERROR,
    REVERSE_SWAP_PERFORMED,

    FINISHED;

    public static final List<PositionStatus> ERROR_STATUSES = Arrays.asList(SWAP_ERROR, REVERSE_SWAP_ERROR);

    public boolean isError() {
        return ERROR_STATUSES.contains(this);
    }
}
