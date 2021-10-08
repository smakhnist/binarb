package com.aa.binarb.service.dex;

import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;

public interface DEXService {
    DexPriceResponse askPrice(String tokenId, String currency);
    DexPriceResponse bidPrice(String tokenId, String currency);
    TokenInfoResponse tokenInfo(String tokenId);
    SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, int deadlineSeconds, Integer gasLimit, Integer gasPrice);
}
