package com.aa.binarb.service.blockchain.bscscan.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
public class GetTransactionReceiptResult {
    private String blockHash;
    private String blockNumber;
    private String contractAddress;
    private String cumulativeGasUsed;
    private String from;
    private String gasUsed;
    private List<GetTransactionReceiptLog> logs;
    private String logsBloom;
    private String status;
    private String to;
    private String transactionHash;
    private String transactionIndex;
    private String type;
}
