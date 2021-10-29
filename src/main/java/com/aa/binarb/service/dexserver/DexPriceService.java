package com.aa.binarb.service.dexserver;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.util.StopWatch2;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DexPriceService {
    private final DexServerHealthMonitor healthMonitor;
    private final RestCallerService restCallerService;

    @Value("${dex.price.service.endpoint.list}")
    private String DEX_PRICE_SERVICE_ENDPOINT_LIST;

    private List<DexPriceProxy> dexPriceProxyPool;
    private final AtomicInteger proxyPoolIndex = new AtomicInteger(0);

    @PostConstruct
    private void init() {
        String[] proxyList = DEX_PRICE_SERVICE_ENDPOINT_LIST.split(",");
        dexPriceProxyPool = new ArrayList<>(proxyList.length);
        for (String proxy : proxyList) {
            dexPriceProxyPool.add(new DexPriceProxy(restCallerService, proxy));
        }
    }

    public DexPriceResponse getPrice(String tokenId, String currency, double amount, boolean isAsk) {
        try {
            int currentSynchronousCallsAmount = healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().incrementAndGet();
            StopWatch2 stopWatch = new StopWatch2();

            int index = proxyPoolIndex.accumulateAndGet(1, (prev, x) -> prev < dexPriceProxyPool.size() - x ? prev + x : 0);
            DexPriceProxy dexPriceProxy = dexPriceProxyPool.get(index);
            DexPriceResponse response = dexPriceProxy.getPrice(tokenId, currency, amount, isAsk);

            healthMonitor.getMaxDexPriceAPISynchronousCallsAmount().accumulateAndGet(currentSynchronousCallsAmount, Math::max);
            healthMonitor.getAvgDexPriceAPISynchronousCallsAmount().addAngGet(currentSynchronousCallsAmount);

            healthMonitor.getCurrentDexPriceAPICallTime().set(stopWatch.stop());
            healthMonitor.getMaxDexPriceAPICallTime().accumulateAndGet(stopWatch.stop(), Math::max);
            healthMonitor.getAvgDexPriceAPICallTime().addAngGet(stopWatch.stop());
            return response;
        } finally {
            healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().decrementAndGet();
        }
    }
}
