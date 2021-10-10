package com.aa.binarb.service.blockchain.bscscan.dto;

import com.aa.binarb.domain.transaction.TransactionDetailsApiResponse;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class GetTransactionByHashResponse implements TransactionDetailsApiResponse {
    private String jsonrpc;
    private Integer id;
    private GetTransactionByHashResult result;
}
