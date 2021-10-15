package com.aa.binarb.service.dex;

import com.aa.binarb.service.dex.dto.DexPriceResponse;

public interface DEXPriceService {
    DexPriceResponse askPrice(String tokenId, String currency, double amount);
    DexPriceResponse bidPrice(String tokenId, String currency, double amount);
    void removeCacheItem(String tokenId, String currency);
}
