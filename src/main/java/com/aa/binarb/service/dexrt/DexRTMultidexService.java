package com.aa.binarb.service.dexrt;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.util.StopWatch2;
import com.aa.dexrt.api.DexOfferLevels;
import com.aa.dexrt.api.MultiDexRequestOffers;
import com.aa.dexrt.api.MultiDexResponseOffers;


import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;

import org.springframework.http.MediaType;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DexRTMultidexService {

    @Value("${dexrt.multidex.offers.endpoint}")
    private String DEXRT_MULTIDEX_OFFERS_ENDPOINT;

    private final HealthMonitor healthMonitor;

    private final Map<MultidexPriceCacheKey, DexOfferLevels> priceCache = new HashMap<>();

    private final RestTemplate restTemplate;

    private long latestKnownBlockNumber = 0;

    public DexOfferLevels getOffers(Instrument instrument, double amount, long latestBlockNumber) {
        if (latestBlockNumber > latestKnownBlockNumber) {
            priceCache.clear();
        }
        latestKnownBlockNumber = latestBlockNumber;

        MultidexPriceCacheKey multidexPriceCacheKey = new MultidexPriceCacheKey(instrument.getPair(), amount);
        if (!priceCache.containsKey(multidexPriceCacheKey)) {
            StopWatch2 requestTimeStopWatch = new StopWatch2();
            MultiDexRequestOffers multiDexRequestOffers = new MultiDexRequestOffers(instrument.getPair(), instrument.getPrimaryDexTokenId(), amount);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            HttpEntity<MultiDexRequestOffers> entity = new HttpEntity<>(multiDexRequestOffers, headers);

            MultiDexResponseOffers multiDexResponseOffers = restTemplate.postForObject(DEXRT_MULTIDEX_OFFERS_ENDPOINT,
                    entity, MultiDexResponseOffers.class);
            if (multiDexResponseOffers != null) {
                healthMonitor.getMultiDexRequestCallTime().add(requestTimeStopWatch.stop());
                priceCache.put(multidexPriceCacheKey, multiDexResponseOffers.getOffers());
            }
        }
        return priceCache.get(multidexPriceCacheKey);
    }
}
