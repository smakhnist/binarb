package com.aa.binarb.service.util;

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
}
