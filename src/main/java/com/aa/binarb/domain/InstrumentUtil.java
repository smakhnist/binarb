package com.aa.binarb.domain;

import com.aa.binarb.configuration.ConfigurationConstants;

public class InstrumentUtil {
    public static String getBaseCurrency(String pair, String quoteCurrency) {
        return pair.substring(0, pair.length() - quoteCurrency.length());
    }

    public static String getBaseCurrency(String pair) {
        return getBaseCurrency(pair, getQuoteCurrency(pair));
    }

    public static String getQuoteCurrency(String pair) {
        for (String quoteCurrency : ConfigurationConstants.SUPPORTED_QUOTE_CURRENCIES) {
            if (pair.endsWith(quoteCurrency)) {
                return quoteCurrency;
            }
        }
        throw new IllegalArgumentException(String.format("Unsupported quote currency for pair %s", pair));
    }
}
