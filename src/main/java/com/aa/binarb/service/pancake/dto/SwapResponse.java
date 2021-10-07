package com.aa.binarb.service.pancake.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class SwapResponse {
    private String transactionHash;

    private Integer error;
    private String reason;
    private String version;
}
