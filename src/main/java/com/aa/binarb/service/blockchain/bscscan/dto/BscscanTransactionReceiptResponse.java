package com.aa.binarb.service.blockchain.bscscan.dto;

import com.aa.binarb.domain.transaction.TransactionReceiptApiResponse;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class BscscanTransactionReceiptResponse implements TransactionReceiptApiResponse {
    private String jsonrpc;
    private Integer id;
    private GetTransactionReceiptResult result;

    @Override
    public TransactionReceiptStatus getStatus() {
        if (result == null) {
            return TransactionReceiptStatus.NOT_AVAILABLE;
        } else {
            if ("0x1".equals(result.getStatus())) {
                return TransactionReceiptStatus.FINISHED;
            } else {
                return TransactionReceiptStatus.ERROR;
            }
        }
    }
}
