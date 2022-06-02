package com.aa.binarb.service.binance.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Data
@NoArgsConstructor
@ToString
public class AccountInformationObject {
    int makerCommission;
    int takerCommission;
    int buyerCommission;
    int sellerCommission;
    boolean canTrade;
    boolean canWithdraw;
    boolean canDeposit;
    long updateTime;
    String accountType;
    List<String> permissions;
    List<BinanceBalanceObject> balances;
}
