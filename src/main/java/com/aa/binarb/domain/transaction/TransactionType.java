package com.aa.binarb.domain.transaction;

import java.util.EnumSet;

public enum TransactionType {
    ENTRY,
    EXIT,
    BINANCE_TRANSFER,
    BINANCE_WITHDRAW,
    BINANCE_CEX_EXECUTION;

    // for both BINANCE_TRANSFER, BINANCE_WITHDRAW we need interrogate TransactionStatus.
    public static final EnumSet<TransactionType> NOT_BLOCKCHAIN_TRANSACTION_TYPES = EnumSet.of(BINANCE_CEX_EXECUTION);
}
