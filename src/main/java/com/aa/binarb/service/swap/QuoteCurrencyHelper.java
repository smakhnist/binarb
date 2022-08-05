package com.aa.binarb.service.swap;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.util.AsyncCachedSupplier;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class QuoteCurrencyHelper {
    private static final String BINANCE_PUBLIC_REST_ENDPOINT = "https://api.binance.com/api/v3/ticker/price";
    private final RestCaller restCaller;

    private final Map<String, AsyncCachedSupplier<BinancePriceResponse>> cache = new HashMap<>();

    @NoArgsConstructor
    @Data
    private static class BinancePriceResponse{
        @JsonProperty("symbol")
        private String symbol;
        @JsonProperty("price")
        private double price;
    }

    private AsyncCachedSupplier<BinancePriceResponse> createAsyncCachedSupplier(String pair) {
        Supplier<BinancePriceResponse> supplier =
                () -> restCaller.callForObject(BINANCE_PUBLIC_REST_ENDPOINT, HttpMethod.GET, Map.of("symbol", pair), BinancePriceResponse.class);
        return new AsyncCachedSupplier<>(supplier, 10000); // each 10 seconds
    }

    public Double getQuoteCurrencyPrice(String quoteCurrency) {
        if (!isStableQuoteCurrency(quoteCurrency)) {
            String quoteCurrencyPair = quoteCurrency + "USDT";
            try {
                if (!cache.containsKey(quoteCurrency)){
                    cache.put(quoteCurrency, createAsyncCachedSupplier(quoteCurrencyPair));
                }
                return cache.get(quoteCurrency).get().price;
            } catch (Exception e) {
                log.error("Unable to retrieve quoteCurrencyPair {}", quoteCurrency, e);
                return null;
            }
        } else {
            return 1.0;
        }
    }

    private static boolean isStableQuoteCurrency(String quoteCurrency) {
        return ConfigurationConstants.STABLES_COINS.contains(quoteCurrency.toUpperCase());
    }
}
