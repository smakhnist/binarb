package com.aa.binarb.service.dexserver;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DexPriceService {
    private final DexServerHealthMonitor healthMonitor;
    private final RestCallerService restCallerService;
    private final AuditService auditService;

    @Value("${dex.price.service.endpoint.list}") // todo back to single endpoint
    private String DEX_PRICE_SERVICE_ENDPOINT_LIST;

    @ReloadableValue("${dex.price.server.requests.per.second}")
    private int MAX_REQUESTS_PER_SECOND;

    private List<DexPriceProxy> dexPriceProxyPool;
    private final AtomicInteger proxyPoolIndex = new AtomicInteger(0);
    private RateLimiter rateLimiter;

    public void init() {
        String[] proxyList = DEX_PRICE_SERVICE_ENDPOINT_LIST.split(",");
        dexPriceProxyPool = new ArrayList<>(proxyList.length);
        for (String proxy : proxyList) {
            dexPriceProxyPool.add(new DexPriceProxy(restCallerService, proxy));
        }

        RateLimiterConfig config = RateLimiterConfig.custom()
                .limitRefreshPeriod(Duration.ofSeconds(1))
                .limitForPeriod((int)(0.99 * MAX_REQUESTS_PER_SECOND * proxyList.length)) // 0.99 multiplayer to give a very small gap for direct calls bypassing limiter
                .build();
        rateLimiter = RateLimiter.of("dex_price_limiter", config);
    }

    public DexPriceResponse getAskPrice(String tokenId, String currency, double amount) {
        return getPrice(tokenId, currency, amount, true, false);
    }

    public DexPriceResponse getBidPrice(String tokenId, String currency, double amount) {
        return getPrice(tokenId, currency, amount, false, false);
    }

    @Deprecated
    public DexPriceResponse getPriceBypassLimiter(String tokenId, String currency, double amount, boolean isAsk) {
        return getPrice(tokenId, currency, amount, isAsk, true);
    }

    private DexPriceResponse getPrice(String tokenId, String currency, double amount, boolean isAsk, boolean bypassRateLimiter) {
        int index = proxyPoolIndex.accumulateAndGet(1, (prev, x) -> prev < dexPriceProxyPool.size() - x ? prev + x : 0);
        DexPriceProxy dexPriceProxy = dexPriceProxyPool.get(index);
        String serviceEndpoint = dexPriceProxy.getServiceEndpoint();
        try {
            Date requestTime = new Date();
            int currentSynchronousCallsAmount = healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().incrementAndGet();
            StopWatch2 stopWatch = new StopWatch2();
            if (!bypassRateLimiter) {
                rateLimiter.acquirePermission();
            }
            DexPriceResponse response = dexPriceProxy.getPrice(tokenId, currency, amount, isAsk);
            response.setRequestTime(requestTime); // adjust requestTime by considering rate limiter

            healthMonitor.getMaxDexPriceAPISynchronousCallsAmount().accumulateAndGet(currentSynchronousCallsAmount, Math::max);
            healthMonitor.getAvgDexPriceAPISynchronousCallsAmount().addAngGet(currentSynchronousCallsAmount);

            healthMonitor.getCurrentDexPriceAPICallTime().set(stopWatch.stop());
            healthMonitor.getMaxDexPriceAPICallTime().accumulateAndGet(stopWatch.stop(), Math::max);
            healthMonitor.getAvgDexPriceAPICallTime().addAngGet(stopWatch.stop());

            if (!"0".equals(response.getError())) {
                healthMonitor.getErrorResponseAmount().incrementAndGet();
                auditService.audit(AuditType.DEX_PRICE_SERVICE_RESPONSE_ERROR,
                                String.format("DexPriceResponse with error. Endpoint: %s",
                                        serviceEndpoint ), response);
            }

            return response;
        } catch (Exception e){
            auditService.audit(AuditType.DEX_PRICE_SERVICE_RESPONSE_ERROR, String.format("Exception during request to dex price server %s", serviceEndpoint), null, null, e);
            healthMonitor.getErrorResponseAmount().incrementAndGet();
            throw e;
        } finally {
            healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().decrementAndGet();
        }
    }
}
