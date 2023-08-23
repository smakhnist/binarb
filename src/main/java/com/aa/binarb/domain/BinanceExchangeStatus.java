package com.aa.binarb.domain;

import java.util.Arrays;
import java.util.List;

public enum BinanceExchangeStatus {
    LOAN_INIT,
    LOAN_FAILED,
    LOAN_DONE,
    DEPOSIT_INIT,
    DEPOSIT_FAILED,
    DEPOSIT_DONE,

    EXCHANGE_INIT,
    EXCHANGE_FAILED,
    EXCHANGE_DONE,

    TRANSFER_TO_MARGIN_INIT,
    TRANSFER_TO_MARGIN_FAILED,
    TRANSFER_TO_MARGIN_DONE,

    TRANSFER_FROM_MARGIN_INIT,
    TRANSFER_FROM_MARGIN_FAILED,
    TRANSFER_FROM_MARGIN_DONE,

    REPAY_INIT,
    REPAY_FAILED,
    REPAY_DONE,

    WITHDRAW_INIT,
    WITHDRAW_FAILED,
    WITHDRAW_DONE,

    OPEN_INIT,
    OPEN_FAILED,
    OPEN_DONE,

    CLOSE_INIT,
    CLOSE_FAILED,
    CLOSE_DONE,

    DEPOSIT_BNB_INIT,
    DEPOSIT_BNB_FAILED,
    DEPOSIT_BNB_DONE;

    public static final List<BinanceExchangeStatus> ERROR_STATUSES = Arrays.asList(DEPOSIT_FAILED, EXCHANGE_FAILED, OPEN_FAILED);

    public boolean isError() {
        return ERROR_STATUSES.contains(this);
    }
}
