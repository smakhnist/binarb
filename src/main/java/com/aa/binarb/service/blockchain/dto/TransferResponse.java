package com.aa.binarb.service.blockchain.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class TransferResponse {
    private String transactionHash;

    private Integer error;
    private String reason;
    private String version;
}
