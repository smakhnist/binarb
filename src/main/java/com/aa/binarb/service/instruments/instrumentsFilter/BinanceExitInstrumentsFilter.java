package com.aa.binarb.service.instruments.instrumentsFilter;

import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.binance.dto.NetworkInformationObject;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BinanceExitInstrumentsFilter extends AbstractInstrumentsFilter {

    private final BinanceInstrumentsInfoService binanceInstrumentsInfoService;

    @Override
    public boolean isAllowPair(String pair) {
        boolean allow = super.isAllowPair(pair);
        if (allow) {
            String coinName = InstrumentUtil.getBaseCurrency(pair);
            allow = checkIsCoinAllowedToDeposit(coinName);
        }
        return allow;
    }

    private boolean checkIsCoinAllowedToDeposit(String coinName) {
        NetworkInformationObject coinNetworkInformationObject = binanceInstrumentsInfoService.getCoinInfo(coinName);
        return coinNetworkInformationObject != null && coinNetworkInformationObject.isDepositEnable();
    }
}
