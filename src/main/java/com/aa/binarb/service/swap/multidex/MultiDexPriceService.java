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
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

@Service
@AllArgsConstructor
public class MultiDexPriceService {

    private final DexRTService dexRTService;
    private final Map<Tuple<String, String>, List<List<DexPathItem>>> pathCache = new ConcurrentHashMap<>();

    public Map<Double, MultiDexOfferLevel> getOffers(Instrument instrument, List<Double> amounts) {
        Map<Double, MultiDexOfferLevel> offers = new HashMap<>();

        String currencyTokenId = ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(instrument.getQuoteCurrency());

        List<List<DexPathItem>> paths = buildMultiDexPaths(instrument.getQuoteCurrency(), currencyTokenId, instrument.getBaseCurrency(), instrument.getPrimaryDexTokenId());
        Map<InstrumentKey, Map<Double, DexOfferLevel>> offersMap = getOffersForDexPaths(paths, instrument.getPair());

        for (Double amount : amounts) {
            MultiDexBestPriceResponse bestAskPrice = getBestAsk(paths, offersMap, amount);
            MultiDexBestPriceResponse bestBidPrice = getBestBid(paths, offersMap, amount);
            if (bestAskPrice != null && bestBidPrice != null) {
                MultiDexOfferLevel multiDexOfferLevel = new MultiDexOfferLevel(amount,
                        bestBidPrice.getBestPrice(),
                        bestAskPrice.getBestPrice(),
                        bestBidPrice.getBestPath(),
                        bestAskPrice.getBestPath());
                offers.put(amount, multiDexOfferLevel);
            }
        }
        return offers;
    }


    public MultiDexOfferLevel getOffer(Instrument instrument, double amount) {
        Map<Double, MultiDexOfferLevel> offers = getOffers(instrument, Collections.singletonList(amount));
        if (!CollectionUtils.isEmpty(offers)) {
            return offers.get(amount);
        } else {
            return null;
        }
    }


    private MultiDexBestPriceResponse getBestBid(List<List<DexPathItem>> paths, Map<InstrumentKey, Map<Double, DexOfferLevel>> offers, double amount) {
        double bestBidPrice = Double.NEGATIVE_INFINITY;
        List<DexPathItem> bestPath = null;

        for (List<DexPathItem> dexPathItems : paths) {
            double currentAmount = amount;
            int i = 0;
            for (; i < dexPathItems.size(); i++) {
                DexPathItem dexPathItem = dexPathItems.get(i);
                if (offers.get(dexPathItem.getInstrumentKey()) == null) {
                    break;
                }

                DexOfferLevel dexOfferLevel = getPriceForAmount(currentAmount, offers.get(dexPathItem.getInstrumentKey()));
                if (dexOfferLevel == null) {
                    break;
                }
                currentAmount = currentAmount / dexOfferLevel.getBid();
            }

            if (i >= dexPathItems.size()) { // if all path completed
                double price = amount / currentAmount;
                if (price > bestBidPrice) {
                    bestBidPrice = price;
                    bestPath = dexPathItems;
                }
            }
        }

        if (bestPath == null) {
            return null;
        }

        return new MultiDexBestPriceResponse(bestPath, bestBidPrice);
    }


    private MultiDexBestPriceResponse getBestAsk(List<List<DexPathItem>> paths, Map<InstrumentKey, Map<Double, DexOfferLevel>> offers, double amount) {
        double bestAskPrice = Double.POSITIVE_INFINITY;
        List<DexPathItem> bestPath = null;

        for (List<DexPathItem> dexPathItems : paths) {
            double currentAmount = amount;
            int i = 0;
            for (; i < dexPathItems.size(); i++) {
                DexPathItem dexPathItem = dexPathItems.get(i);
                if (offers.get(dexPathItem.getInstrumentKey()) == null) {
                    break;
                }

                DexOfferLevel dexOfferLevel = getPriceForAmount(currentAmount, offers.get(dexPathItem.getInstrumentKey()));
                if (dexOfferLevel == null) {
                    break;
                };
                currentAmount = currentAmount / dexOfferLevel.getAsk();
            }

            if (i >= dexPathItems.size()) { // if all path completed
                double price = amount / currentAmount;
                if (price < bestAskPrice) {
                    bestAskPrice = price;
                    bestPath = dexPathItems;
                }
            }
        }
        if (bestPath == null) {
            return null;
        }

        return new MultiDexBestPriceResponse(bestPath, bestAskPrice);
    }

    private DexOfferLevel getPriceForAmount(double amount, Map<Double, DexOfferLevel> offers) {
        for (Map.Entry<Double, DexOfferLevel> offerLevelEntry : offers.entrySet()) {
            if (amount <= offerLevelEntry.getKey()) {
                return offerLevelEntry.getValue();
            }
        }
        return null;
    }

    private Map<InstrumentKey, Map<Double, DexOfferLevel>> getOffersForDexPaths(List<List<DexPathItem>> dexPaths, String pair) {
        Map<InstrumentKey, Map<Double, DexOfferLevel>> offersMap = new HashMap<>();
        for (List<DexPathItem> dexPathItem : dexPaths) {
            int i = 0;
            for (; i < dexPathItem.size(); i++) {
                InstrumentKey instrumentKey = dexPathItem.get(i).getInstrumentKey();
                if (!offersMap.containsKey(instrumentKey)) {
                    DexOfferRT dexOfferRT = dexRTService.getLastPrice(instrumentKey);
                    if (dexOfferRT == null) {
                        break;
                    }
                    offersMap.put(instrumentKey, new TreeMap<>(dexOfferRT.getOfferLevels()));
                }
            }
        }
        return offersMap;
    }

    private List<List<DexPathItem>> buildMultiDexPaths(String coinFrom, String tokenFrom, String coinTo, String tokenTo) {
        List<List<DexPathItem>> cacheValue;
        Tuple<String, String> tuple = new Tuple<>(coinFrom, coinTo);

        if ((cacheValue = pathCache.get(tuple)) == null) {
            List<List<DexPathItem>> result = new ArrayList<>();
            for (Map.Entry<String, String> currencyEntry : ConfigurationConstants.QUOTE_CURRENCY_TOKENS.entrySet()) {
                for (DexPathItem dexPathFirstLevel : buildFromToPaths(coinFrom, tokenFrom, currencyEntry.getKey(), currencyEntry.getValue())) {
                    for (DexPathItem dexPathSecondLevel : buildFromToPaths(currencyEntry.getKey(), currencyEntry.getValue(), coinTo, tokenTo)) {
                        List<DexPathItem> dexPathItems = new ArrayList<>();
                        dexPathItems.add(dexPathFirstLevel);
                        dexPathItems.add(dexPathSecondLevel);
                        result.add(dexPathItems);
                    }
                }

            }
            pathCache.put(tuple, result);
            return result;
        } else {
            return cacheValue;
        }
    }

    private List<DexPathItem> buildFromToPaths(String coinFrom, String tokenFrom, String coinTo, String tokenTo) {
        if (!coinFrom.equals(coinTo)) {
            List<DexPathItem> dexPathItems = new ArrayList<>();

            for (DexInfo dexInfo : DexInfo.values()) {
                String pair;
                pair = coinTo + coinFrom;

                InstrumentKey instrumentKey = new InstrumentKey(pair, dexInfo);
                DexPathItem dexPathItem = new DexPathItem();
                dexPathItem.setDex(dexInfo);
                dexPathItem.setTokenFrom(tokenFrom);
                dexPathItem.setTokenTo(tokenTo);
                dexPathItem.setInstrumentKey(instrumentKey);
                dexPathItems.add(dexPathItem);
            }
            return dexPathItems;
        } else {
            return new ArrayList<>();
        }
    }
}
