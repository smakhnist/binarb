package com.aa.binarb.service.dexrt;

import java.util.List;

import com.aa.dexrt.api.DexOfferRT;

public interface DEXRTService {
    List<DexOfferRT> getBidOffer(String tokenId, String currencyTokenId, List<Number> amounts, String dexTokenId);
}
