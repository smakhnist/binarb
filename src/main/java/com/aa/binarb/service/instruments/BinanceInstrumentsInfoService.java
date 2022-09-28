package com.aa.binarb.service.instruments;

import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.AllCoinsInformationObject;
import com.aa.binarb.service.binance.dto.CrossMarginDataObject;
import com.aa.binarb.service.binance.dto.ExchangeInfoObject;
import com.aa.binarb.service.binance.dto.ExchangeInfoSymbolObject;
import com.aa.binarb.service.binance.dto.NetworkInformationObject;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class BinanceInstrumentsInfoService {
    private final BinanceDirectApiService binanceDirectApiService;
    private final Environment environment;

    private static final String NETWORK = "BSC";

    private final Map<String, NetworkInformationObject> coinInfoMap = new HashMap<>();
    private final Map<String, ExchangeInfoSymbolObject> symbolInfoMap = new HashMap<>();
    private final Map<String, CrossMarginDataObject> crossMarginMap = new HashMap<>();

    @PostConstruct
    private void postConstruct() {
        StrategyType strategyType = StrategyType.getStrategyType(environment);

        if (strategyType.equals(StrategyType.BINANCE_EXIT)) {
            for (AllCoinsInformationObject allCoinsInformationObject : binanceDirectApiService.getCoins()) {
                for (NetworkInformationObject networkInformationObject : allCoinsInformationObject.getNetworkList()) {
                    if (networkInformationObject.getNetwork().equalsIgnoreCase(NETWORK)) {
                        coinInfoMap.put(allCoinsInformationObject.getCoin(), networkInformationObject);
                    }
                }
            }
        }

        if (strategyType.equals(StrategyType.BINANCE_SHORT) || strategyType.equals(StrategyType.BINANCE_LONG)) {
            ExchangeInfoObject exchangeInfoObject = binanceDirectApiService.getExchangeInfo();
            for (ExchangeInfoSymbolObject exchangeInfoSymbolObject : exchangeInfoObject.getSymbols()) {
                symbolInfoMap.put(exchangeInfoSymbolObject.getSymbol(), exchangeInfoSymbolObject);
            }

            List<CrossMarginDataObject> crossMarginDataObjectList = binanceDirectApiService.getCrossMarginInfo();
            for (CrossMarginDataObject crossMarginDataObject : crossMarginDataObjectList) {
                crossMarginMap.put(crossMarginDataObject.getCoin(), crossMarginDataObject);
            }
        }
    }

    public NetworkInformationObject getCoinInfo(String coin) {
        return coinInfoMap.get(coin);
    }

    public ExchangeInfoSymbolObject getExchangeSymbolInfo(String pair) {
        return symbolInfoMap.get(pair);
    }

    public CrossMarginDataObject getMarginCoinInfo(String coin) {
        return crossMarginMap.get(coin);
    }

}
