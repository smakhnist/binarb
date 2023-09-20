package com.aa.binarb.service.swap;

import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.swap.strategies.BinanceExitStrategy;
import com.aa.binarb.service.swap.strategies.BinanceLongStrategy;
import com.aa.binarb.service.swap.strategies.BinanceMarginExitStrategy;
import com.aa.binarb.service.swap.strategies.BinanceMarginSpotExitStrategy;
import com.aa.binarb.service.swap.strategies.BinanceShortStrategy;
import com.aa.binarb.service.swap.strategies.BinarbStrategy;
import com.aa.binarb.service.swap.strategies.BlockingMarginExitStrategy;
import com.aa.binarb.service.swap.strategies.DexArbitrageStrategy;
import com.aa.binarb.service.swap.strategies.PriceRecorderStrategy;
import com.aa.binarb.service.swap.strategies.SpreadHuntStrategy;
import org.springframework.context.ApplicationContext;

public class StrategiesFactory {

    public static BinarbStrategy getStrategy(ApplicationContext context, StrategyType strategyType) {
        switch (strategyType) {
            case BINANCE_EXIT:
                return context.getBean(BinanceExitStrategy.class);
            case BINANCE_MARGIN_EXIT:
                return context.getBean(BinanceMarginExitStrategy.class);
            case BINANCE_SHORT:
                return context.getBean(BinanceShortStrategy.class);
            case BINANCE_LONG:
                return context.getBean(BinanceLongStrategy.class);
            case PRICE_RECORDER:
                return context.getBean(PriceRecorderStrategy.class);
            case DEX_ARBITRAGE:
                return context.getBean(DexArbitrageStrategy.class);
            case SPREAD_HUNT:
                return context.getBean(SpreadHuntStrategy.class);
            case BLOCKING_MARGIN_EXIT:
                return context.getBean(BlockingMarginExitStrategy.class);
            case BINANCE_MARGIN_SPOT_EXIT:
                return context.getBean(BinanceMarginSpotExitStrategy.class);
            case BLOCKING_MARGIN_SPOT_EXIT:
                return context.getBean(BlockingMarginSpotExitStrategy.class);
            default:
                throw new IllegalArgumentException(String.format("Unknown strategy type %s", strategyType));
        }

    }
}
