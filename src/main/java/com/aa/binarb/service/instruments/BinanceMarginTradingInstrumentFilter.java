package com.aa.binarb.service.instruments;

import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.binance.dto.ExchangeInfoSymbolObject;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Conditional(StrategyType.BINANCE_LONG_OR_BINANCE_SHORT_CONDITION.class)
@Service
@RequiredArgsConstructor
public class BinanceMarginTradingInstrumentFilter extends AbstractInstrumentsFilter {

    private final BinanceInstrumentsInfoService binanceInstrumentsInfoService;

    @Override
    public boolean isAllowPair(String pair) {
        boolean allow = super.isAllowPair(pair);
        if (allow) {
            ExchangeInfoSymbolObject exchangeInfoSymbolObject = binanceInstrumentsInfoService.getExchangeSymbolInfo(pair);
            allow = exchangeInfoSymbolObject != null && exchangeInfoSymbolObject.getIsMarginTradingAllowed();
        }
        return allow;
    }
}
