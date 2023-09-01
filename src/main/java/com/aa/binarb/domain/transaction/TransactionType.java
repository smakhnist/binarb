package com.aa.binarb.domain.transaction;

import java.util.EnumSet;

public enum TransactionType {
    ENTRY,
    EXIT,
    DEPOSIT_CONTRACT,
    BINANCE_TRANSFER,
    BINANCE_WITHDRAW,
    BINANCE_BNB_WITHDRAW,
    BINANCE_CEX_EXECUTION,
    BINANCE_MARGIN_OPEN,
    BINANCE_MARGIN_CLOSE;

    // for both BINANCE_TRANSFER, BINANCE_WITHDRAW we need interrogate TransactionStatus.
    public static final EnumSet<TransactionType> NOT_BLOCKCHAIN_TRANSACTION_TYPES = EnumSet.of(BINANCE_CEX_EXECUTION, BINANCE_MARGIN_OPEN, BINANCE_MARGIN_CLOSE);
}
