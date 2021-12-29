package com.aa.binarb.service.binance.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class WithdrawHistoryObject {
    private String address;
    private double amount;
    private String applyTime;
    private String coin;
    private String id;
    private String withdrawOrderId;
    private String network;
    private int transferType;
    private int status;
    private double transactionFee;
    private int confirmNo;
    private String info;
    private String txId;
}
