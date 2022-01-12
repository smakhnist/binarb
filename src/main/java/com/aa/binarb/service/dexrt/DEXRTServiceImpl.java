package com.aa.binarb.service.dexrt;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.util.NetUtil;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

public class DEXRTServiceImpl {

    List<DexPriceResponse> getBidOffer(String tokenId, String currencyTokenId, double[] amount, String dexTokenId){
            String url = NetUtil.buildUrl(getActiveNodeEndpoint(), "price");

            List<DexPriceResponse> resultList = new ArrayList<>(amounts.length);
            for (double amount : amounts) {
                long requestTime = System.currentTimeMillis();
                final Map<String, Object> params = Map.of("token_id", tokenId,
                        "currency_token_id", currencyTokenId,
                        "amount", String.valueOf(amount),
                        "offer_side", "0",
                        "dex_token_id", dexTokenId);
                DexPriceResponse response = restCallerService.callForObject(url, HttpMethod.GET, new HttpHeaders(), params, DexPriceResponse.class);
                response.setAmount(amount);
                response.setRequestTime(requestTime);
                response.setResponseTime(System.currentTimeMillis());
                resultList.add(response);
            }

            return resultList;

    }
}
