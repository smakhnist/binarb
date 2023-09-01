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

    // With these statuses, we can move a position to errors or closed and open new positions
    public static final List<PositionStatus> INACTIVE_STATUSES = Arrays.asList(SWAP_ERROR, FINISHED);

}
