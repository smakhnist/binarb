package com.aa.binarb.service.instruments;

import com.aa.binarb.service.StrategyType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Conditional(StrategyType.DEX_ARBITRAGE_OR_SPREAD_HUNT_CONDITION.class)
@ConditionalOnExpression
public class DefaultInstrumentsFilter extends AbstractInstrumentsFilter{
}
