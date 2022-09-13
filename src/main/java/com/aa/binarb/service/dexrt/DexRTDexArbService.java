package com.aa.binarb.service.dexrt;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.util.StopWatch2;
import com.aa.dexrt.api.DexArbRequestOffers;
import com.aa.dexrt.api.DexArbResponseOffers;
import com.aa.dexrt.api.MultiDexRequestOffers;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
@RequiredArgsConstructor
public class DexRTDexArbService {
    @Value("${dexrt.dexarb.offers.endpoint}")
    private String DEXRT_DEXARB_OFFERS_ENDPOINT;

    private final HealthMonitor healthMonitor;

    private final RestTemplate restTemplate;

    private long latestKnownBlockNumber = 0;

    private int callsToDexArb = 0;


    public DexArbResponseOffers getOffers(Instrument instrument, double amount, long latestBlockNumber) {
        StopWatch2 requestTimeStopWatch = new StopWatch2();
        if (latestBlockNumber > latestKnownBlockNumber) {
            latestKnownBlockNumber = latestBlockNumber;
            healthMonitor.getDexCallsPerBlock().add(callsToDexArb);
            callsToDexArb = 0;
        }
        callsToDexArb++;
        DexArbRequestOffers dexArbRequestOffers = new DexArbRequestOffers(instrument.getPair(), instrument.getPrimaryDexTokenId(), amount);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<DexArbRequestOffers> entity = new HttpEntity<>(dexArbRequestOffers, headers);

        DexArbResponseOffers dexArbResponseOffers = restTemplate.postForObject(DEXRT_DEXARB_OFFERS_ENDPOINT,
                entity, DexArbResponseOffers.class);
        healthMonitor.getDexArbRequestCallTime().add(requestTimeStopWatch.stop());
        return dexArbResponseOffers;
    }
}
