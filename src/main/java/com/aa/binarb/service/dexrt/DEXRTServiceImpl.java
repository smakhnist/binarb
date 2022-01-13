package com.aa.binarb.service.dexrt;

import java.util.List;
import java.util.Map;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.util.NetUtil;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.dexrt.api.DexPriceResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class DEXRTServiceImpl implements DEXRTService {
    private final RestCallerService restCallerService;

    @Value("${dexrt.primary.api.endpoint}")
    private String primaryDexrtEndpoint;

    @Value("${dexrt.secondary.api.endpoint}")
    private String secondaryDexrtEndpoint;

    public List<DexPriceResponse> getBidOffer(String tokenId, String currencyTokenId, List<Number> amounts, String dexTokenId) {
        String url = NetUtil.buildUrl(getActiveDexrtInstance(), "quotes");

        long requestTime = System.currentTimeMillis();
        final Map<String, Object> params = Map.of("token_id", tokenId,
                "currency_token_id", currencyTokenId,
                "amounts", amounts,
                "offer_side", "0",
                "dex_token_id", dexTokenId);
        return restCallerService.callForObject(url, HttpMethod.GET, new HttpHeaders(), params, List.class);
    }

    // todo implement instance selector with 'health-check' call
    private String getActiveDexrtInstance() {
        return primaryDexrtEndpoint;
    }
}
