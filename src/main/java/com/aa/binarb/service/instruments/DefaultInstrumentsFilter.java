package com.aa.binarb.service.instruments;

import com.aa.binarb.service.StrategyType;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class DefaultInstrumentsFilter extends AbstractInstrumentsFilter{
}
