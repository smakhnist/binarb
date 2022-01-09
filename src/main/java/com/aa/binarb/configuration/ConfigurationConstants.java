package com.aa.binarb.configuration;

import java.util.Map;
import java.util.Set;

import com.aa.binarb.domain.DexName;

public class ConfigurationConstants {
    public static final Map<String, String> QUOTE_CURRENCY_TOKENS =
            Map.of("BNB", "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c",
                    "BUSD", "0xe9e7cea3dedca5984780bafc599bd69add087d56",
                    "ETH", "0x2170ed0880ac9a755fd29b2688956bd959f933f8",
                    "USDT", "0x55d398326f99059fF775485246999027B3197955",
                    "BTC", "0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c");

    public static final Set<String> SUPPORTED_QUOTE_CURRENCIES = QUOTE_CURRENCY_TOKENS.keySet();

    public static final Map<DexName, String> DEX_NAME_TOKENS = Map.of(
            DexName.PANCAKESWAP, "0x10ED43C718714eb63d5aA57B78B54704E256024E",
            DexName.BAKERYSWAP, "0xcde540d7eafe93ac5fe6233bee57e1270d3e330f",
            DexName.BISWAP, "0x3a6d8cA21D1CF76F653A67577FA0D27453350dD8");

    private ConfigurationConstants() {
    }
}
