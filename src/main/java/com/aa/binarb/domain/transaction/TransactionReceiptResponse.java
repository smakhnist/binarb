package com.aa.binarb.domain.transaction;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.web3j.protocol.core.methods.response.TransactionReceipt;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionReceiptResponse {

    TransactionReceipt transactionReceipt;

    public TransactionReceiptStatus getStatus() {
        if (transactionReceipt == null) {
            return TransactionReceiptStatus.NOT_AVAILABLE;
        } else {
            if ("0x1".equals(transactionReceipt.getStatus())) {
                return TransactionReceiptStatus.FINISHED;
            } else {
                return TransactionReceiptStatus.ERROR;
            }
        }
    }


}
