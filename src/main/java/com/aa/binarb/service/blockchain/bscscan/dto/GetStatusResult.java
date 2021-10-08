package com.aa.binarb.service.blockchain.bscscan.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class GetStatusResult {
    private String isError;
    private String errDescription;
}
