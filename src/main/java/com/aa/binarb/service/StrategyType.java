package com.aa.binarb.service;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public enum StrategyType {
    SPREAD_HUNT,
    BINANCE_EXIT,
    BINANCE_MARGIN_EXIT,
    BINANCE_MARGIN_SPOT_EXIT,
    BINANCE_SHORT,
    BINANCE_LONG,
    PRICE_RECORDER,
    BLOCKING_MARGIN_EXIT,
    BLOCKING_MARGIN_SPOT_EXIT,
    DEX_ARBITRAGE;

    public static final String STRATEGY_TYPE_PROPERTY = "binarb.strategy.type";

    public static List<StrategyType> getStrategyTypes(Environment environment) {
        String strategyTypeStr = Objects.requireNonNull(environment.getProperty(STRATEGY_TYPE_PROPERTY),
                String.format("Mandatory '%s' property is not defined", STRATEGY_TYPE_PROPERTY));
        List<StrategyType> strategies = new ArrayList<>();
        for (String strategy : strategyTypeStr.split(",")) {
            strategies.add(StrategyType.valueOf(strategy.toUpperCase()));
        };
        return strategies;
    }
}
