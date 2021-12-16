package com.aa.binarb.service.blockchain.bscscan.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigInteger;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class TransferCoreInfo {
    private Double fee;
    private Double feeUsd;

    private BigInteger gasPrice;
    private BigInteger gas;
    private BigInteger gasUsed;

    private double value;
    private String symbol;

    private String sender;
    private String recipient;

    private Double bnbUsdPrice;
}
