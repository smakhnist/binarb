package com.aa.binarb.configuration;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class ConfigurationConstants {
    public static final String BNB_ADDRESS = "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c";
    public static final String CHI_ADDRESS = "0x0000000000004946c0e9f43f4dee607b0ef1fa1c";

    public static final Map<String, String> QUOTE_CURRENCY_TOKENS =
            Map.of("BNB", BNB_ADDRESS,
                    "BUSD", "0xe9e7cea3dedca5984780bafc599bd69add087d56",
                    "ETH", "0x2170ed0880ac9a755fd29b2688956bd959f933f8",
                    "USDT", "0x55d398326f99059fF775485246999027B3197955",
                    "BTC", "0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c");

    public final static List<String> PRICE_ROUTE_COINS = List.of(
            "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c", // WBNB
            "0xe9e7cea3dedca5984780bafc599bd69add087d56", // BUSD
            "0x2170ed0880ac9a755fd29b2688956bd959f933f8", // ETH
            "0x55d398326f99059fF775485246999027B3197955", // USDT
            "0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c", // BTCB
            "0x8AC76a51cc950d9822D68b83fE1Ad97B32Cd580d", // USDC
            "0x0E09FaBB73Bd3Ade0a17ECC321fD13a19e81cE82" // CAKE
    );

    public static final Set<String> SUPPORTED_QUOTE_CURRENCIES = QUOTE_CURRENCY_TOKENS.keySet();

    public static final Set<String> STABLES_COINS = Set.of("USDT", "BUSD");

    private ConfigurationConstants() {
    }
}
