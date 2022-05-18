package com.aa.binarb.service.dex;

import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.dex.dto.TransferResponse;

import java.util.List;

public interface DEXService {
    TokenInfoResponse tokenInfo(String tokenId);
    SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, String dexTokenId, int deadlineSeconds, Integer gasLimit, Integer gasPrice, List<String> path);
    TransferResponse transfer(String recipient, String tokenId, double amount, Integer gasLimit, Integer gasPrice);
}
