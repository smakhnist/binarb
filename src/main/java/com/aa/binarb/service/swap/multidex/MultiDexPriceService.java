package com.aa.binarb.service.swap.multidex;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.util.Tuple;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.dexrt.api.DexOfferRT;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@AllArgsConstructor
public class MultiDexPriceService {

    private final DexRTService dexRTService;
    private final Map<Tuple<String, String>,List<List<DexPath>>> pathCache = new ConcurrentHashMap<>();

    public Map<Double, MultiDexOfferLevel> getOffers(Instrument instrument) {
        Map<Double, MultiDexOfferLevel> offers = new HashMap();
        String currencyTokenId = ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(instrument.getQuoteCurrency());

        List<List<DexPath>> paths = buildMultiDexPaths(instrument.getQuoteCurrency(), currencyTokenId, instrument.getBaseCurrency(), instrument.getPrimaryDexTokenId());

        Map<Double, Map<String, Map<String, DexOfferLevel>>> offersMap = new HashMap<>();
        for (List<DexPath> dexPaths : paths) {
            int i=0;
            for (; i < dexPaths.size(); i++) {
                DexOfferRT dexOfferRT = dexRTService.getLastPrice(dexPaths.get(i).getInstrumentKey());
                if (dexOfferRT == null) {
                    break;
                }
                for (Map.Entry<Double, DexOfferLevel> offerLevelEntry : dexOfferRT.getOfferLevels().entrySet()) {
                    offersMap.putIfAbsent(offerLevelEntry.getKey(), new HashMap<>());
                    offersMap.get(offerLevelEntry.getKey()).putIfAbsent(dexOfferRT.getDex(), new HashMap<>());
                    offersMap.get(offerLevelEntry.getKey()).get(dexOfferRT.getDex()).put(dexOfferRT.getPair(), offerLevelEntry.getValue());
                }
            }
        }

        if (!offersMap.isEmpty()) {
            for (Map.Entry<Double, Map<String, Map<String, DexOfferLevel>>> offersEntry : offersMap.entrySet()) {
                double amount = offersEntry.getKey();
                MultiDexBestPriceResponse bestAskPrice = getBestAsk(paths, offersEntry.getValue(), amount);
                MultiDexBestPriceResponse bestBidPrice = getBestBid(paths, offersEntry.getValue(), amount);
                if (bestAskPrice != null && bestBidPrice != null) {
                    MultiDexOfferLevel multiDexOfferLevel = new MultiDexOfferLevel(amount,
                            bestBidPrice.getBestPrice(),
                            bestAskPrice.getBestPrice(),
                            bestBidPrice.getBestPath(),
                            bestAskPrice.getBestPath());
                    offers.put(amount, multiDexOfferLevel);
                }
            }
        }

        return offers;
    }

    MultiDexBestPriceResponse getBestBid(List<List<DexPath>> paths, Map<String, Map<String, DexOfferLevel>> offers, double amount) {
        double bestBidPrice = Double.NEGATIVE_INFINITY;
        List<DexPath> bestPath = null;

        for (List<DexPath> dexPaths : paths) {
            double currentAmount = amount;
            int i = 0;
            for (; i < dexPaths.size(); i++) {
                DexPath dexPath = dexPaths.get(i);
                DexOfferLevel dexOfferLevel = offers.get(dexPath.getPair()).get(dexPath.getDex().name());
                if (dexOfferLevel == null) {
                    break;
                }
                currentAmount = currentAmount / dexOfferLevel.getBid();
            }

            if (i >= dexPaths.size()) { // if all path completed
                double price = amount / currentAmount;
                if (price > bestBidPrice) {
                    bestBidPrice = price;
                    bestPath = dexPaths;
                }
            }

        }

        if (bestPath == null) {
            return null;
        }

        return new MultiDexBestPriceResponse(bestPath, bestBidPrice);
    }


    MultiDexBestPriceResponse getBestAsk(List<List<DexPath>> paths, Map<String, Map<String, DexOfferLevel>> offers, double amount) {
        double bestAskPrice = Double.POSITIVE_INFINITY;
        List<DexPath> bestPath = null;

        for (List<DexPath> dexPaths : paths) {
            double currentAmount = amount;
            int i = 0;
            for (; i < dexPaths.size(); i++) {
                DexPath dexPath = dexPaths.get(i);
                DexOfferLevel dexOfferLevel = offers.get(dexPath.getPair()).get(dexPath.getDex().name());
                if (dexOfferLevel == null) {
                    break;
                }
                currentAmount = currentAmount / dexOfferLevel.getAsk();
            }

            if (i >= dexPaths.size()) { // if all path completed
                double price = amount / currentAmount;
                if (price < bestAskPrice) {
                    bestAskPrice = price;
                    bestPath = dexPaths;
                }
            }
        }

        if (bestPath == null) {
            return null;
        }

        return new MultiDexBestPriceResponse(bestPath, bestAskPrice);
    }

    private List<List<DexPath>> buildMultiDexPaths(String coinFrom, String tokenFrom, String coinTo, String tokenTo) {
        List<List<DexPath>> cacheValue;
        Tuple<String, String> tuple = new Tuple<>(coinFrom, coinTo);

        if ((cacheValue = pathCache.get(tuple)) == null) {
            List<List<DexPath>> result = new ArrayList<>();
            for (Map.Entry<String, String> currencyEntry : ConfigurationConstants.QUOTE_CURRENCY_TOKENS.entrySet()) {
                for (DexPath dexPathFirstLevel : buildFromToPaths(coinFrom, tokenFrom, currencyEntry.getKey(), currencyEntry.getValue())) {
                    for (DexPath dexPathSecondLevel : buildFromToPaths(currencyEntry.getKey(), currencyEntry.getValue(), coinTo, tokenTo)) {
                        List<DexPath> dexPaths = new ArrayList<>();
                        dexPaths.add(dexPathFirstLevel);
                        dexPaths.add(dexPathSecondLevel);
                        result.add(dexPaths);
                    }
                }

            }
            pathCache.put(tuple, result);
            return result;
        } else {
            return cacheValue;
        }
    }

    private List<DexPath> buildFromToPaths(String coinFrom, String tokenFrom, String coinTo, String tokenTo) {
        if (!coinFrom.equals(coinTo)) {
            List<DexPath> dexPaths = new ArrayList<>();

            for (DexInfo dexInfo : DexInfo.values()) {
                InstrumentKey instrumentKey = new InstrumentKey(coinFrom + coinTo, dexInfo);
                DexPath dexPath = new DexPath();
                dexPath.setDex(dexInfo);
                dexPath.setCoinFrom(coinFrom);
                dexPath.setTokenFrom(tokenFrom);
                dexPath.setTokenTo(tokenTo);
                dexPath.setInstrumentKey(instrumentKey);
                dexPath.setCoinTo(coinTo);
                dexPaths.add(dexPath);
            }
            return dexPaths;
        } else {
            return new ArrayList<>();
        }
    }
}
