package com.aa.binarb.service.blockchain.dto;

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
public class SwapCoreInfo {
    private Double fee;
    private Double feeUsd;

    private BigInteger gasPrice;
    private BigInteger gas;
    private BigInteger gasUsed;

    private double fromValue;
    private double toValue;
    private String fromSymbol;
    private String toSymbol;

    private Double bnbUsdPrice;

}
