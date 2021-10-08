package com.aa.binarb.service.dex;

import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import static com.aa.binarb.util.CollectionUtil.mapOf;

@Service
@RequiredArgsConstructor
public class DEXPriceServiceImpl implements DEXPriceService {
    private final RestCallerService restCallerService;

    @Value("${dex.service.endpoint}")
    private String SERVICE_ENDPOINT;
    private String BID_SERVICE_ENDPOINT;
    private String ASK_SERVICE_ENDPOINT;

    @Value("${dex.service.max.requests.per.second}")
    private int MAX_REQUESTS_PER_SECOND;
    private long MIN_DELAY_PER_REQUEST_MILLIS;

    private final Object LOCK_OBJECT = new Object();

    private long lastTimeApiRequest = 0;

    @PostConstruct
    private void init() {
        MIN_DELAY_PER_REQUEST_MILLIS = 1000L / MAX_REQUESTS_PER_SECOND;
        BID_SERVICE_ENDPOINT = NetUtil.buildUrl(SERVICE_ENDPOINT, "bid_price");
        ASK_SERVICE_ENDPOINT = NetUtil.buildUrl(SERVICE_ENDPOINT, "ask_price");
    }

    private final Map<String, DexPriceResponse> cache = new ConcurrentHashMap<>();

    public DexPriceResponse bidPrice(String tokenId, String currency) {
        return getPrice(tokenId, currency, BID_SERVICE_ENDPOINT);
    }

    public DexPriceResponse askPrice(String tokenId, String currency) {
        return getPrice(tokenId, currency, ASK_SERVICE_ENDPOINT);
    }

    private DexPriceResponse getPrice(String tokenId, String currency, String url) {
        boolean needCall;
        synchronized (LOCK_OBJECT) {
            needCall = lastTimeApiRequest - System.currentTimeMillis() > MIN_DELAY_PER_REQUEST_MILLIS;
            if (needCall) {
                lastTimeApiRequest = System.currentTimeMillis();
            }
        }
        DexPriceResponse response;
        if (needCall) {
            Map<String, Object> params = mapOf("token_id", tokenId,
                    "currency", currency);
            response = restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, DexPriceResponse.class);
            Date apiResponseTime = new Date();
            response.setApiResponseTime(apiResponseTime);
            response.setProxyResponseTime(apiResponseTime);
            cache.put(tokenId, response);
        } else {
            response = cache.get(tokenId);
            response.setProxyResponseTime(new Date());
        }
        return response;
    }
}
