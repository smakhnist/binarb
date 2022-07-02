package com.aa.binarb.service.instruments;

import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.AllCoinsInformationObject;
import com.aa.binarb.service.binance.dto.NetworkInformationObject;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class BinanceCoinInfoService {
    private final BinanceDirectApiService binanceDirectApiService;

    private static final String NETWORK = "BSC";

    private  final Map<String, NetworkInformationObject> coinInfoMap = new HashMap<>();

    @PostConstruct
    private void postConstruct() {
        for (AllCoinsInformationObject allCoinsInformationObject : binanceDirectApiService.getCoins()) {
            for (NetworkInformationObject networkInformationObject : allCoinsInformationObject.getNetworkList()) {
                if (networkInformationObject.getNetwork().equalsIgnoreCase(NETWORK)) {
                    coinInfoMap.put(allCoinsInformationObject.getCoin(), networkInformationObject);
                }
            }
        }
    }

    public NetworkInformationObject getCoinInfo(String coin) {
        return coinInfoMap.get(coin);
    }

}
