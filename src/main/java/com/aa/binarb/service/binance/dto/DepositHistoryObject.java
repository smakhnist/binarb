package com.aa.binarb.service.binance.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class DepositHistoryObject {
    double amount;
    String coin;
    String network;
    int status;
    String address;
    String addressTag;
    String txId;
    long insertTime;
    int transferType;
    String unlockConfirm;
    String confirmTimes;
}
