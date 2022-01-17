package com.aa.binarb.service.dexrt;

import java.util.List;
import java.util.Map;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.util.NetUtil;
import com.aa.dexrt.api.DexPriceResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class DEXRTServiceImpl implements DEXRTService {
    public static final String GET_QUOTES_REST_PATH = "quotes";
    private final RestCaller restCaller;
    private final DEXRTInstanceSelector dexrtInstanceSelector;
    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public List<DexPriceResponse> getBidOffer(String tokenId, String currencyTokenId, List<Number> amounts, String dexTokenId) {
        String url = NetUtil.buildUrl(dexrtInstanceSelector.getActiveAPIInstance(), GET_QUOTES_REST_PATH);

        final Map<String, Object> params = Map.of("token_id", tokenId,
                "currency_token_id", currencyTokenId,
                "amounts", amounts,
                "offer_side", "0",
                "dex_token_id", dexTokenId);
        List<Map<String, Object>> result = restCaller.callForObject(url, HttpMethod.GET, new HttpHeaders(), params, List.class);
        return OBJECT_MAPPER.convertValue(result, new TypeReference<>() {
        });
    }
}
