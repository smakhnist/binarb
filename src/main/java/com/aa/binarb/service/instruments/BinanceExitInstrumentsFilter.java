package com.aa.binarb.service.instruments;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.AllCoinsInformationObject;
import com.aa.binarb.service.binance.dto.NetworkInformationObject;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.List;

@Conditional(StrategyType.BINANCE_EXIT_CONDITION.class)
@Service
@RequiredArgsConstructor
public class BinanceExitInstrumentsFilter extends AbstractInstrumentsFilter {

    private final BinanceCoinInfoService binanceCoinInfoService;

    @Override
    public boolean isAllowInstrument(Instrument instrument) {
        boolean allow = super.isAllowInstrument(instrument);
        if (allow) {
            String coinName = instrument.getPair().replace(instrument.getQuoteCurrency(), "");
            allow = checkIsCoinAllowedToDeposit(coinName);
        }
        return allow;
    }

    private boolean checkIsCoinAllowedToDeposit(String coinName) {
        NetworkInformationObject coinNetworkInformationObject = binanceCoinInfoService.getCoinInfo(coinName);
        return coinNetworkInformationObject != null && coinNetworkInformationObject.isDepositEnable();
    }
}
