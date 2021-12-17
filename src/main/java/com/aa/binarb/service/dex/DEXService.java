package com.aa.binarb.service.dex;

import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.transfer.dto.TransferResponse;

public interface DEXService {
    TokenInfoResponse tokenInfo(String tokenId);
    SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, int deadlineSeconds, Integer gasLimit, Integer gasPrice);
    TransferResponse transfer(String recipient, String tokenId, double amount, Integer gasLimit, Integer gasPrice);
}
