package com.aa.binarb.service.bscscan.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class GetTransactionReceiptResponse {
    private String jsonrpc;
    private Integer id;
    private GetTransactionReceiptResult result;
}
