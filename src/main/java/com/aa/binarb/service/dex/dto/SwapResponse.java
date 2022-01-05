package com.aa.binarb.service.dex.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.Date;

@Data
@NoArgsConstructor
@ToString
public class SwapResponse {
    private String transactionHash;

    private Integer error;
    private String reason;
    private String version;
    private Date requestTime;
    private Date responseTime;
}
