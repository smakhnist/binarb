package com.aa.binarb.service;

import lombok.Getter;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.util.Objects;

public enum StrategyType {
    SPREAD_HUNT,
    BINANCE_EXIT,
    BINANCE_SHORT,
    DEX_ARBITRAGE;

    public static final String STRATEGY_TYPE_PROPERTY = "binarb.strategy.type";


    public static class SPREAD_HUNT_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context) == SPREAD_HUNT;
        }
    }

    public static class BINANCE_EXIT_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context) == BINANCE_EXIT;
        }
    }

    public static class DEX_ARBITRAGE_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context) == DEX_ARBITRAGE;
        }
    }

    public static class BINANCE_SHORT_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context) == BINANCE_SHORT;
        }
    }

    public static class DEX_ARBITRAGE_OR_SPREAD_HUNT_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context) == SPREAD_HUNT || getStrategyType(context) == DEX_ARBITRAGE;
        }
    }

    private static StrategyType getStrategyType(ConditionContext context) {
        return getStrategyType(context.getEnvironment());
    }

    public static StrategyType getStrategyType(Environment environment) {
        String strategyTypeStr = Objects.requireNonNull(environment.getProperty(STRATEGY_TYPE_PROPERTY),
                String.format("Mandatory '%s' property is not defined", STRATEGY_TYPE_PROPERTY));
        return StrategyType.valueOf(strategyTypeStr.toUpperCase());
    }
}
