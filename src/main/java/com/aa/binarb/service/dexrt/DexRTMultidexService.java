package com.aa.binarb.service.dexrt;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.util.StopWatch2;
import com.aa.dexrt.api.MultiDexOfferLevel;
import com.aa.dexrt.api.MultiDexRequestOffers;
import com.aa.dexrt.api.MultiDexResponseOffers;


import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;

import org.springframework.http.MediaType;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DexRTMultidexService {

    @Value("${dexrt.multidex.offers.endpoint}")
    private String DEXRT_MULTIDEX_OFFERS_ENDPOINT;

    private final HealthMonitor healthMonitor;

    private final Map<MultidexPriceCacheKey, Map<Double, MultiDexOfferLevel>> priceCache;

    private final RestTemplate restTemplate;

    private long latestKnownBlockNumber = 0;

    public Map<Double, MultiDexOfferLevel> getOffers(Instrument instrument, double amount, long latestBlockNumber) {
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
            healthMonitor.getMultiDexRequestCallTime().add(requestTimeStopWatch.stop());
            Map<Double, MultiDexOfferLevel> offers =  multiDexResponseOffers != null ? multiDexResponseOffers.getOffers() : null;
            priceCache.put(multidexPriceCacheKey, offers);
        }
        return priceCache.get(multidexPriceCacheKey);
    }
}
