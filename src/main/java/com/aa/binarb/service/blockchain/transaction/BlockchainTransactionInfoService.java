package com.aa.binarb.service.blockchain.transaction;

import com.aa.binarb.domain.transaction.TransactionReceiptApiResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.SwapCoreInfo;

public interface BlockchainTransactionInfoService {
    TransactionReceiptApiResponse getTransactionReceiptApiResponse(String transactionHash);
    double getCurrentChainCoinPriceUsd();
    SwapCoreInfo buildSwapCoreInfo(String transactionHash, TransactionReceiptApiResponse transactionReceiptApiResponse, double chainCoinUsdPrice);
}
