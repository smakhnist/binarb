package com.aa.binarb.service.pancake;

import java.util.HashMap;
import java.util.Map;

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

import static com.aa.binarb.util.CollectionUtil.mapOf;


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
        Map<String, Object> params = mapOf("token_id", tokenId,
                                            "currency", currency);
        return restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, PancakePriceResponse.class);
    }

    public PancakeSwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut,int deadlineSeconds, double slippagePercent, Integer gasLimit, Double gasPrice) {
        String url = NetUtil.buildUrl(SERVICE_ENDPOINT, "swap");
        Map<String, Object> params = mapOf("token_from", tokenFrom,
                                            "token_to", tokenTo,
                                            "amount", String.valueOf(amountIn),
                                            "deadline_seconds", String.valueOf(deadlineSeconds),
                                            "slippage_percent", String.valueOf(slippagePercent),
                                            "min_amount_out", String.valueOf(minAmountOut),
                                            "gas_limit",String.valueOf(gasLimit),
                                            "gas_price",String.valueOf(gasPrice));
        return restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, PancakeSwapResponse.class);
    }

}
