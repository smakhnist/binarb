package com.aa.binarb.configuration;

import java.util.Map;
import java.util.Set;

import com.aa.binarb.domain.DexName;

public class ConfigurationConstants {
    public static final Map<String, String> QUOTE_CURRENCY_TOKENS =
            Map.of("BNB", "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c",
                    "BUSD", "0xe9e7cea3dedca5984780bafc599bd69add087d56");
                    // todo add USDT,BTC,ETH,

    public static final Set<String> SUPPORTED_QUOTE_CURRENCIES = QUOTE_CURRENCY_TOKENS.keySet();

    // todo add DexName.PANCAKESWAP -> exchange token
    public static final Map<DexName, String> DEX_NAME_TOKENS = Map.of();

    private ConfigurationConstants() {
    }
}
