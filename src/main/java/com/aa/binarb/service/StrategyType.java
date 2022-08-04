package com.aa.binarb.service;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.Objects;

public enum StrategyType {
    SPREAD_HUNT,
    BINANCE_EXIT,
    DEX_ARBITRAGE;

    public static final String STRATEGY_TYPE_PROPERTY = "binarb.strategy.type";

    public static class SPREAD_HUNT_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context).equalsIgnoreCase(SPREAD_HUNT.name());
        }
    }

    public static class BINANCE_EXIT_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context).equalsIgnoreCase(BINANCE_EXIT.name());
        }
    }

    public static class DEX_ARBITRAGE_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context).equalsIgnoreCase(DEX_ARBITRAGE.name());
        }
    }

    public static class SPREAD_HUNT_OR_BINANCE_EXIT_PRICE_RECORD_SUPPLIER implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            String strategyType = getStrategyType(context);
            return strategyType.equalsIgnoreCase(SPREAD_HUNT.name()) || strategyType.equalsIgnoreCase(BINANCE_EXIT.name());
        }
    }

    private static String getStrategyType(ConditionContext context) {
        return Objects.requireNonNull(context.getEnvironment().getProperty(STRATEGY_TYPE_PROPERTY),
                String.format("Mandatory '%s' property is not defined", STRATEGY_TYPE_PROPERTY));
    }
}
