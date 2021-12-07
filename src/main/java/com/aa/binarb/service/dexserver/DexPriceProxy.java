package com.aa.binarb.service.dexserver;

import java.util.Date;
import java.util.Map;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.util.NetUtil;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

class DexPriceProxy {
    private final RestCallerService restCallerService;

    private final String serviceEndpoint;
    private final String bidServiceEndpoint;
    private final String askServiceEndpoint;

    public DexPriceProxy(RestCallerService restCallerService, String serviceEndpoint) {
        this.restCallerService = restCallerService;
        this.serviceEndpoint = serviceEndpoint;
        this.bidServiceEndpoint = NetUtil.buildUrl(serviceEndpoint, "bid_price");
        this.askServiceEndpoint = NetUtil.buildUrl(serviceEndpoint, "ask_price");
    }

    public DexPriceResponse getPrice(String tokenId, String currency, double amount, boolean isAsk) {
        Date requestTime = new Date();
        final Map<String, Object> params = Map.of("token_id", tokenId, "currency", currency, "amount", String.valueOf(amount));
        String url = isAsk ? askServiceEndpoint : bidServiceEndpoint;
        DexPriceResponse response = restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, DexPriceResponse.class);
        response.setRequestTime(requestTime);
        response.setApiResponseTime(new Date());
        return response;
    }

    public String getServiceEndpoint() {
        return serviceEndpoint;
    }
}
