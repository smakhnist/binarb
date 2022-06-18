package com.aa.binarb.service.blockchain.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.Date;
import java.util.List;

@Data
@NoArgsConstructor
@ToString
public class SwapResponse {
    private String transactionHash;
    private List<String> path;

    private Integer error;
    private String reason;
    private String version;
    private Date requestTime;
    private Date responseTime;
}
