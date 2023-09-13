package com.aa.binarb.service.instruments.instrumentsFilter;

import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.service.instruments.instrumentsFilter.AbstractInstrumentsFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BinanceMarginTradingInstrumentFilter extends AbstractInstrumentsFilter {

    private final BinanceInstrumentsInfoService binanceInstrumentsInfoService;

    @Override
    public boolean isAllowPair(String pair) {
        boolean allow = super.isAllowPair(pair);
        if (allow) {
            allow = binanceInstrumentsInfoService.isMarginablePair(pair);
        }
        return allow;
    }
}
