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

    // for BINANCE
    BINANCE_DEPOSIT_INIT,
    BINANCE_DEPOSIT_FAILED,
    BINANCE_DEPOSIT_DONE,

    BINANCE_EXCHANGE_INIT,
    BINANCE_EXCHANGE_FAILED,
    BINANCE_EXCHANGE_DONE,

    BINANCE_WITHDRAW_INIT,
    BINANCE_WITHDRAW_FAILED,
    BINANCE_WITHDRAW_DONE,

    FINISHED;

    public static final List<PositionStatus> ERROR_STATUSES = Arrays.asList(SWAP_ERROR, REVERSE_SWAP_ERROR, BINANCE_DEPOSIT_FAILED, BINANCE_EXCHANGE_FAILED);

    public boolean isError() {
        return ERROR_STATUSES.contains(this);
    }
}
