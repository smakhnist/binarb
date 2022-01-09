package com.aa.binarb.service.dex;

import java.util.List;

import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.dex.dto.TransferResponse;

public interface DEXService {
    TokenInfoResponse tokenInfo(String tokenId);
    SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, String dexTokenId, int deadlineSeconds, Integer gasLimit, Integer gasPrice);
    TransferResponse transfer(String recipient, String tokenId, double amount, Integer gasLimit, Integer gasPrice);
    List<DexPriceResponse> getBidOffer(String tokenId, String currencyTokenId, double[] amount, String dexTokenId);
}
