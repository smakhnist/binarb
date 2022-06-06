package com.aa.binarb.service.binance;

import lombok.Getter;

import java.util.EnumSet;

public enum DepositStatus {
    PENDING(0),
    SUCCESS(1),
    CREATED(6);

    @Getter
    private int code;

    DepositStatus(int code) {
        this.code = code;
    }

    public static DepositStatus fromCode(int code){
        for (DepositStatus depositStatus : values()){
            if (depositStatus.code == code){
                return depositStatus;
            }
        }
        throw new IllegalArgumentException(String.format("Undefined DepositStatus code '%d'", code));
    }
}
