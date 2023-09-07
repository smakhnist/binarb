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

    REVERSE_POSITION_INIT,
    REVERSE_POSITION_FAILED,
    REVERSE_POSITION_DONE,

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


    // With these statuses, we can move a position to errors or closed and open new positions
    public static final List<BinanceExchangeStatus> INACTIVE_STATUSES = Arrays.asList(OPEN_DONE, OPEN_FAILED, EXCHANGE_DONE, REVERSE_POSITION_DONE, WITHDRAW_DONE, EXCHANGE_FAILED, null);

}
