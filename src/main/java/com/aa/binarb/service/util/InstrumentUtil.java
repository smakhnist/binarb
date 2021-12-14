package com.aa.binarb.service.util;

import java.util.Map;

import com.aa.binarb.domain.Instrument;

public class InstrumentUtil {
    public static String getCoinFromPair(String pair) {
        if (pair.endsWith("BNB")) {
            return "BNB";
        } else if (pair.endsWith("BUSD") || pair.endsWith("USDT")) {
            return "BUSD";
        } else {
            throw new RuntimeException(String.format("Unable to recognize entry token. Instrument: %s", pair));
        }
    }

    public static double getAmount(Instrument instrument, Map<String, Number> AMOUNTS) {
        Number amount = AMOUNTS.get(instrument.getQuoteCurrency());
        if (amount == null) {
            throw new RuntimeException(String.format("Unable to get amount for %s", instrument.getQuoteCurrency()));
        }
        return amount.doubleValue();
    }
}
