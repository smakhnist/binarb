package com.aa.binarb.service.blockchain.bscscan.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigInteger;

@Data
@NoArgsConstructor
@Builder
@AllArgsConstructor
@ToString
public class TransactionCoreInfoRecord {
    private String symbol;
    private String address;
    private String dataHashed;
    private BigInteger data;
    private String error;
    private String errorStackTrace;
}
