package com.aa.binarb.service.dexserver;

import java.util.List;

import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dexserver.api.Pair;
import com.aa.binarb.service.dexserver.api.SubscribedCallback;

public interface DexPriceServerClient {
    boolean isSubscribed(String clientId, Pair pair, boolean isAsk);

    void subscribe(String clientId, List<Pair> pairs, RequestType requestType, SubscribedCallback callback);

    void unsubscribe(String clientId, List<Pair> pairs, RequestType requestType);

    void unsubscribeAll(String clientId);

    DexPriceResponse askPrice(String name, String tokenId, String currency, double amount);
    DexPriceResponse bidPrice(String name, String tokenId, String currency, double amount);

    DexPriceResponse askPriceDirect(String name, String tokenId, String currency, double amount);
    DexPriceResponse bidPriceDirect(String name, String tokenId, String currency, double amount);
}
