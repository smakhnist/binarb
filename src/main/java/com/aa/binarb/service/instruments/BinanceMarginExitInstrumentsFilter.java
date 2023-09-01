package com.aa.binarb.service.instruments;

import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.binance.dto.NetworkInformationObject;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Conditional(StrategyType.BINANCE_MARGIN_EXIT_CONDITION.class)
@Service
@RequiredArgsConstructor
public class BinanceMarginExitInstrumentsFilter extends AbstractInstrumentsFilter {

    private final BinanceInstrumentsInfoService binanceInstrumentsInfoService;

    @Override
    public boolean isAllowPair(String pair) {
        boolean allow = super.isAllowPair(pair);
        if (allow) {
            allow = checkPair(pair);
        }
        return allow;
    }

    private boolean checkPair(String pair) {
        // allow for deposit enabled, allow for marginable pair.
        // TODO: add filter by loan limit
        String coinName = InstrumentUtil.getBaseCurrency(pair);
        NetworkInformationObject coinNetworkInformationObject = binanceInstrumentsInfoService.getCoinInfo(coinName);
        return coinNetworkInformationObject != null && coinNetworkInformationObject.isDepositEnable() && binanceInstrumentsInfoService.isMarginablePair(pair);
    }
}
