package com.aa.binarb.service.pancake;

import com.aa.binarb.service.pancake.dto.PancakePriceResponse;
import com.aa.binarb.service.pancake.dto.PancakeSwapResponse;
import com.aa.binarb.service.pancake.dto.TokenInfoResponse;

public interface PancakeService {
    PancakePriceResponse askPrice(String tokenId, String currency);
    PancakePriceResponse bidPrice(String tokenId, String currency);
    TokenInfoResponse tokenInfo(String tokenId);
    PancakeSwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut,int deadlineSeconds, double slippagePercent, Integer gasLimit, Double gasPrice);
}
