package com.aa.binarb.service.binance;

import lombok.Getter;

import java.util.EnumSet;

public enum WithdrawStatus {
    EMAIL_SENT(0),
    CANCELLED(1),
    AWAITING_APPROVAL(2),
    REJECTED(3),
    PROCESSING(4),
    FAILURE(5),
    COMPLETED(6);

    @Getter
    private int code;

    WithdrawStatus(int code) {
        this.code = code;
    }

    public static EnumSet<WithdrawStatus> ERROR_STATUS_SET = EnumSet.of(FAILURE, CANCELLED, REJECTED);

    public static EnumSet<WithdrawStatus> TRANSACTION_SENDED_STATUS_SET = EnumSet.of(COMPLETED, PROCESSING);

    public static WithdrawStatus fromCode(int code){
        for (WithdrawStatus withdrawStatus : values()){
            if (withdrawStatus.code == code){
                return withdrawStatus;
            }
        }
        throw new IllegalArgumentException(String.format("Undefined WithdrawStatus code '%d'", code));
    }
}
