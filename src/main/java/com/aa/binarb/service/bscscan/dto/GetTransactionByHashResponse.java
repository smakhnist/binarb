package com.aa.binarb.service.bscscan.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class GetTransactionByHashResponse {
    private String jsonrpc;
    private Integer id;
    private GetTransactionByHashResult result;
}
