package com.aa.binarb.service;

import java.util.Objects;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

public interface StrategyType {
    String STRATEGY_TYPE_PROPERTY = "binarb.strategy.type";
    String RECORDER_ONLY_PROPERTY = "binarb.strategy.recorder_only";

    String SPREAD_HUNT = "spread_hunt";
    String BINANCE_EXIT = "binance_exit";
    String DEX_ARBITRAGE = "dex_arbitrage";

    class SPREAD_HUNT_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context).equals(SPREAD_HUNT) && !isRecorderOnly(context);
        }
    }

    class BINANCE_EXIT_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context).equals(BINANCE_EXIT) && !isRecorderOnly(context);
        }
    }

    class DEX_ARBITRAGE_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return getStrategyType(context).equals(DEX_ARBITRAGE) && !isRecorderOnly(context);
        }
    }

    class RECORDER_ONLY_CONDITION implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return isRecorderOnly(context);
        }
    }

    class SPREAD_HUNT_OR_BINANCE_EXIT_PRICE_RECORD_SUPPLIER implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            String strategyType = getStrategyType(context);
            return strategyType.equals(SPREAD_HUNT) || strategyType.equals(BINANCE_EXIT);
        }
    }

    static String getStrategyType(ConditionContext context) {
        return Objects.requireNonNull(context.getEnvironment().getProperty(STRATEGY_TYPE_PROPERTY),
                String.format("Mandatory '%s' property is not defined", STRATEGY_TYPE_PROPERTY));
    }

    static boolean isRecorderOnly(ConditionContext context) {
        return context.getEnvironment().getProperty(RECORDER_ONLY_PROPERTY, Boolean.class, false);
    }
}
