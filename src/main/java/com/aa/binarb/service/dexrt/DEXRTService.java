package com.aa.binarb.service.dexrt;

import java.util.List;

import com.aa.dexrt.api.DexPriceResponse;

public interface DEXRTService {
    List<DexPriceResponse> getBidOffer(String tokenId, String currencyTokenId, List<Number> amounts, String dexTokenId);
}
