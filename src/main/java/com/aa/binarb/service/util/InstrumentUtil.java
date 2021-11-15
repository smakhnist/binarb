package com.aa.binarb.service.util;

import java.util.Map;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.service.dexserver.api.Pair;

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

    public static Pair instrumentToPair(Instrument instrument, Map<String, Number> AMOUNTS) {
        double amount = getAmount(instrument, AMOUNTS);
        return instrumentToPair(instrument, amount);
    }

    public static Pair instrumentToPair(Instrument instrument, double amount) {
        return new Pair(instrument.getPair(), instrument.getPrimaryDexTokenId(), instrument.getQuoteCurrency(), amount);
    }

    public static double getAmount(Instrument instrument, Map<String, Number> AMOUNTS) {
        Number amount = AMOUNTS.get(instrument.getQuoteCurrency());
        if (amount == null) {
            throw new RuntimeException(String.format("Unable to get amount for %s", instrument.getQuoteCurrency()));
        }
        return amount.doubleValue();
    }
}
