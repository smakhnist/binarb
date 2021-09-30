package com.aa.binarb.service.pancake;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.pancake.dto.PancakePriceResponse;
import com.aa.binarb.service.pancake.dto.PancakeSwapResponse;
import com.aa.binarb.service.pancake.dto.TokenInfoResponse;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;


@Service
@RequiredArgsConstructor
public class PancakeServiceImpl implements PancakeService {

    private final RestCallerService restCallerService;

    @Value("${pancake.service.endpoint}")
    private String SERVICE_ENDPOINT;


    public PancakePriceResponse bidPrice(String tokenId, String currency) {
        return getPrice(tokenId, currency, "bid_price");
    }
    public PancakePriceResponse askPrice(String tokenId, String currency) {
        return getPrice(tokenId, currency, "ask_price");
    }

    public TokenInfoResponse tokenInfo(String tokenId) {
        String url = NetUtil.buildUrl(SERVICE_ENDPOINT, "token_info");

        Map<String, Object> params = new HashMap<>();
        params.put("token_id", tokenId);

        return restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, TokenInfoResponse.class);
    }

    private PancakePriceResponse getPrice(String tokenId, String currency, String path) {
        String url = NetUtil.buildUrl(SERVICE_ENDPOINT, path);

        Map<String, Object> params = new HashMap<>();
        params.put("token_id", tokenId);
        params.put("currency", currency);

        return restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, PancakePriceResponse.class);
    }

    public PancakeSwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut,int deadlineSeconds, double slippagePercent) {
        String url = NetUtil.buildUrl(SERVICE_ENDPOINT, "swap");

        Map<String, Object> params = new HashMap<>();
        params.put("token_from", tokenFrom);
        params.put("token_to", tokenTo);
        params.put("amount", String.valueOf(amountIn));
        params.put("deadline_seconds", String.valueOf(deadlineSeconds));
        params.put("slippage_percent", String.valueOf(slippagePercent));
        params.put("min_amount_out", String.valueOf(minAmountOut));

        return restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, PancakeSwapResponse.class);
    }

}
