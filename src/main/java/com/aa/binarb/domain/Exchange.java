package com.aa.binarb.domain;

public enum Exchange {
    BINANCE,
    GATEIO,
    HUOBI;

    public static Exchange fromString(String exchange) {
        for (Exchange e : values()) {
            if (e.name().equalsIgnoreCase(exchange)) {
                return e;
            }
        }
        throw new IllegalArgumentException(String.format("Unknown exchange:%s", exchange));
    }
}
