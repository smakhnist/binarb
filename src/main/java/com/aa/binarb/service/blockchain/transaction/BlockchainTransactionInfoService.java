package com.aa.binarb.service.blockchain.transaction;

import com.aa.binarb.domain.transaction.TransactionReceiptResponse;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;

public interface BlockchainTransactionInfoService {
    TransactionReceiptResponse getTransactionReceiptResponse(String transactionHash);
    SwapCoreInfo buildSwapCoreInfo(String transactionHash, TransactionReceiptResponse transactionReceiptResponse, double chainCoinUsdPrice);
}
