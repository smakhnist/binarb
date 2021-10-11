package com.aa.binarb.service.blockchain.bscscan.dto;

import com.aa.binarb.domain.transaction.TransactionReceiptApiResponse;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class GetTransactionReceiptResponse implements TransactionReceiptApiResponse {
    private String jsonrpc;
    private Integer id;
    private GetTransactionReceiptResult result;
}
