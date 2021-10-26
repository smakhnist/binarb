package com.aa.binarb.service.dexserver;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.util.NetUtil;
import com.aa.binarb.util.StopWatch2;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;


import javax.annotation.PostConstruct;
import java.util.Date;
import java.util.Map;

import static com.aa.binarb.util.CollectionUtil.mapOf;

@Component
@RequiredArgsConstructor
public class DexPriceService {
    private final DexServerHealthMonitor healthMonitor;
    private final RestCallerService restCallerService;

    @Value("${dex.price.service.endpoint}")
    private String SERVICE_ENDPOINT;
    private String BID_SERVICE_ENDPOINT;
    private String ASK_SERVICE_ENDPOINT;

    @PostConstruct
    private void init() {
        BID_SERVICE_ENDPOINT = NetUtil.buildUrl(SERVICE_ENDPOINT, "bid_price");
        ASK_SERVICE_ENDPOINT = NetUtil.buildUrl(SERVICE_ENDPOINT, "ask_price");
    }

    public DexPriceResponse getPrice(String tokenId, String currency, double amount, boolean isAsk) {
        final Date requestTime = new Date();
        DexPriceResponse response;

            final Map<String, Object> params = mapOf("token_id", tokenId, "currency", currency, "amount", String.valueOf(amount));
            try {
                int currentSynchronousCallsAmount = healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().incrementAndGet();
                StopWatch2 stopWatch = new StopWatch2();
                String url = isAsk ? ASK_SERVICE_ENDPOINT : BID_SERVICE_ENDPOINT;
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

            response.setApiResponseTime(apiResponseTime);
            response.setCache(false);

        response.setRequestTime(requestTime);
        return response;
    }
}
