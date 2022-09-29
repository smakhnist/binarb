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
import java.util.ArrayList;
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
    private final List<String> marginablePairs = new ArrayList<>();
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
            List<CrossMarginDataObject> crossMarginDataObjects = binanceDirectApiService.getCrossMarginInfo();
            crossMarginDataObjects.forEach(crossMarginDataObject -> marginablePairs.addAll(crossMarginDataObject.getMarginablePairs()));

            List<CrossMarginDataObject> crossMarginDataObjectList = binanceDirectApiService.getCrossMarginInfo();
            for (CrossMarginDataObject crossMarginDataObject : crossMarginDataObjectList) {
                crossMarginMap.put(crossMarginDataObject.getCoin(), crossMarginDataObject);
            }
        }
    }

    public NetworkInformationObject getCoinInfo(String coin) {
        return coinInfoMap.get(coin);
    }

    public boolean isMarginablePair(String pair) {
        return marginablePairs.contains(pair);
    }

    public CrossMarginDataObject getMarginCoinInfo(String coin) {
        return crossMarginMap.get(coin);
    }

}
