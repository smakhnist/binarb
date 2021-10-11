package com.aa.binarb.service;

import java.util.Objects;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

public interface StrategyType {
    String STRATEGY_TYPE_PROPERTY = "binarb.strategy.type";

    String SPREAD_HUNT = "spread_hunt";
    String BINANCE_EXIT = "binance_exit";
    String DEX_ARBITRAGE = "dex_arbitrage";

    class SPREAD_HUNT_OR_BINANCE_EXIT implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            String strategyType = Objects.requireNonNull(context.getEnvironment().getProperty(STRATEGY_TYPE_PROPERTY),
                    String.format("Mandatory '%s' property is not defined", STRATEGY_TYPE_PROPERTY));
            return strategyType.equals(SPREAD_HUNT) || strategyType.equals(BINANCE_EXIT);
        }
    }
}
