package com.aa.binarb.service.swap;

import java.util.Set;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class QuoteCurrencyHelper {
    public static Double getQuoteCurrencyPrice(DatabankService databankService, String quoteCurrency) {
        if (!isStableQuoteCurrency(quoteCurrency)) {
            String quoteCurrencyPair = quoteCurrency + "USDT";
            try {
                DatabankQuote quoteCurrencyUsdQuote = databankService.lastQuote(quoteCurrencyPair);
                return quoteCurrencyUsdQuote.getBid();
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
