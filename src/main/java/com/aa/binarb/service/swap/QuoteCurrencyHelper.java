package com.aa.binarb.service.swap;

import com.aa.binarb.configuration.ConfigurationConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class QuoteCurrencyHelper {
    public Double getQuoteCurrencyPrice(String quoteCurrency) {
        if (!isStableQuoteCurrency(quoteCurrency)) {
            String quoteCurrencyPair = quoteCurrency + "USDT";
            try {
//                DatabankQuote quoteCurrencyUsdQuote = dexRTService.lastQuote(quoteCurrencyPair);
//                return quoteCurrencyUsdQuote.getBid();
                return 0.0; // TODO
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
