package com.aa.binarb.domain.transaction;

import java.util.EnumSet;

public enum TransactionType {
    ENTRY,
    EXIT,
    BINANCE_TRANSFER,
    BINANCE_WITHDRAW,
    BINANCE_CEX_EXECUTION;

    public static final EnumSet<TransactionType> NOT_BLOCKCHAIN_TRANSACTION_TYPES = EnumSet.of(BINANCE_WITHDRAW, BINANCE_CEX_EXECUTION);
}
