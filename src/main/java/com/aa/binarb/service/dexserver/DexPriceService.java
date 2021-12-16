package com.aa.binarb.service.dexserver;

import java.util.Date;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.util.StopWatch2;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Deprecated // after migration to dexrt
public class DexPriceService {
    private final DexServerHealthMonitor healthMonitor;
    private final RestCallerService restCallerService;
    private final AuditService auditService;

    @Value("${dex.price.service.endpoint}") // todo back to single endpoint
    private String DEX_PRICE_SERVICE_ENDPOINT;

    private DexPriceProxy dexPriceProxy;

    @PostConstruct
    private void init() {
        dexPriceProxy = new DexPriceProxy(restCallerService, DEX_PRICE_SERVICE_ENDPOINT);
    }

    public DexPriceResponse getAskPrice(String tokenId, String currency, double amount) {
        return getPrice(tokenId, currency, amount, true);
    }

    public DexPriceResponse getBidPrice(String tokenId, String currency, double amount) {
        return getPrice(tokenId, currency, amount, false);
    }

    private DexPriceResponse getPrice(String tokenId, String currency, double amount, boolean isAsk) {
        try {
            Date requestTime = new Date();
            int currentSynchronousCallsAmount = healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().incrementAndGet();
            StopWatch2 stopWatch = new StopWatch2();
            DexPriceResponse response = dexPriceProxy.getPrice(tokenId, currency, amount, isAsk);
            response.setRequestTime(requestTime); // adjust requestTime by considering rate limiter

            healthMonitor.getMaxDexPriceAPISynchronousCallsAmount().accumulateAndGet(currentSynchronousCallsAmount, Math::max);
            healthMonitor.getAvgDexPriceAPISynchronousCallsAmount().addAngGet(currentSynchronousCallsAmount);

            healthMonitor.getCurrentDexPriceAPICallTime().set(stopWatch.stop());
            healthMonitor.getMaxDexPriceAPICallTime().accumulateAndGet(stopWatch.stop(), Math::max);
            healthMonitor.getAvgDexPriceAPICallTime().addAngGet(stopWatch.stop());

            if (!"0".equals(response.getError())) {
                healthMonitor.getErrorResponseAmount().incrementAndGet();
                auditService.audit(AuditType.DEX_PRICE_SERVICE_RESPONSE_ERROR, String.format("DexPriceResponse with error. Endpoint: %s", dexPriceProxy.getServiceEndpoint()), response);
            }

            return response;
        } catch (Exception e) {
            auditService.audit(AuditType.DEX_PRICE_SERVICE_RESPONSE_ERROR, String.format("Exception during request to dex price server %s", dexPriceProxy.getServiceEndpoint()), null, null, e);
            healthMonitor.getErrorResponseAmount().incrementAndGet();
            throw e;
        } finally {
            healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().decrementAndGet();
        }
    }
}
