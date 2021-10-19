package com.aa.binarb.service.dex;

import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.NetUtil;
import com.aa.binarb.util.StopWatch2;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import static com.aa.binarb.util.CollectionUtil.mapOf;

@Service
@RequiredArgsConstructor
@Slf4j
public class DEXPriceServiceImpl implements DEXPriceService {
    private final RestCallerService restCallerService;
    private final HealthMonitor healthMonitor;

    @Value("${dex.service.endpoint}")
    private String SERVICE_ENDPOINT;
    private String BID_SERVICE_ENDPOINT;
    private String ASK_SERVICE_ENDPOINT;

    @ReloadableValue("${dex.service.max.requests.per.second}")
    private int MAX_REQUESTS_PER_SECOND;

    private final Object LOCK_OBJECT = new Object();

    private long lastTimeApiRequest = Long.MIN_VALUE;

    @PostConstruct
    private void init() {
        BID_SERVICE_ENDPOINT = NetUtil.buildUrl(SERVICE_ENDPOINT, "bid_price");
        ASK_SERVICE_ENDPOINT = NetUtil.buildUrl(SERVICE_ENDPOINT, "ask_price");
    }

    private final Map<String, DexPriceResponse> cache = new ConcurrentHashMap<>();

    public DexPriceResponse bidPrice(String tokenId, String currency, double amount) {
        String cacheId = getCacheId(tokenId, currency, false);
        return getPrice(tokenId, currency, amount, BID_SERVICE_ENDPOINT, cacheId);
    }

    public DexPriceResponse askPrice(String tokenId, String currency, double amount) {
        String cacheId = getCacheId(tokenId, currency, true);
        return getPrice(tokenId, currency, amount, ASK_SERVICE_ENDPOINT, cacheId);
    }

    private DexPriceResponse getPrice(String tokenId, String currency, double amount, String url, String cacheId) {
        final Date requestTime = new Date();
        boolean permitCall;
        synchronized (LOCK_OBJECT) {
            long diffMs = System.currentTimeMillis() - lastTimeApiRequest;
            permitCall = diffMs > 1000L / MAX_REQUESTS_PER_SECOND;
            if (!permitCall && !cache.containsKey(cacheId)) {
                log.warn("performing an explicit API call cause cache for tokenId {} is empty, even though difference between previous call is {} ms", tokenId, diffMs);
                permitCall = true;
            }
            if (permitCall) {
                lastTimeApiRequest = System.currentTimeMillis();
            }
        }
        DexPriceResponse response;
        if (permitCall) {
            final Map<String, Object> params = mapOf("token_id", tokenId, "currency", currency, "amount", String.valueOf(amount));
            try {
                int currentSynchronousCallsAmount = healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().incrementAndGet();
                StopWatch2 stopWatch = new StopWatch2();
                response = restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, DexPriceResponse.class);
                healthMonitor.getMaxDexPriceAPISynchronousCallsAmount().accumulateAndGet(currentSynchronousCallsAmount, Math::max);
                healthMonitor.getAvgDexPriceAPISynchronousCallsAmount().addAngGet(currentSynchronousCallsAmount);

                healthMonitor.getCurrentDexPriceAPICallTime().set(stopWatch.stop());
                healthMonitor.getMaxDexPriceAPICallTime().accumulateAndGet(stopWatch.stop(), Math::max);
                healthMonitor.getAvgDexPriceAPICallTime().addAngGet(stopWatch.stop());
            } finally {
                healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().decrementAndGet();
            }

            Date apiResponseTime = new Date();
            // store statistics of price refresh frequency
            Date prevApiResponseTime = cache.get(cacheId) != null ? cache.get(cacheId).getApiResponseTime() : apiResponseTime;
            long priceRefreshMillis = apiResponseTime.getTime() - prevApiResponseTime.getTime();
            healthMonitor.getCurrentPriceRefreshMillis().set(priceRefreshMillis);
            healthMonitor.getMaxPriceRefreshMillis().accumulateAndGet(priceRefreshMillis, Math::max);
            healthMonitor.getAvgPriceRefreshMillis().addAngGet(priceRefreshMillis);

            response.setApiResponseTime(apiResponseTime);
            response.setCache(false);
            cache.put(cacheId, response);
        } else {
            response = cache.get(cacheId);
            response.setCache(true);
        }
        response.setRequestTime(requestTime);
        response.setProxyResponseTime(new Date());
        return response;
    }

    public void removeCacheItem(String tokenId, String currency) {
        cache.remove(getCacheId(tokenId, currency, true));
        cache.remove(getCacheId(tokenId, currency, false));
    }

    private String getCacheId(String tokenId, String currency, boolean isAsk) {
        return tokenId + "_" + currency + "_" + (isAsk ? "ask" : "bid");
    }
}
