package com.aa.binarb.service.dexrt;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.dexrt.api.MultiDexOfferLevel;
import com.aa.dexrt.api.MultiDexRequestOffers;
import com.aa.dexrt.api.MultiDexResponseOffers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DexRTMultidexService {

    @Value("${dexrt.multidex.offers.endpoint}")
    private String DEXRT_MULTIDEX_OFFERS_ENDPOINT;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final RestTemplate restTemplate;

    public Map<Double, MultiDexOfferLevel> getOffers(InstrumentKey instrumentKey, List<Double> amounts) {
        MultiDexRequestOffers multiDexRequestOffers = new MultiDexRequestOffers(instrumentKey.getPair(), instrumentKey.getDex().name(), amounts);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<MultiDexRequestOffers> entity = new HttpEntity<>(multiDexRequestOffers, headers);

        MultiDexResponseOffers multiDexResponseOffers = restTemplate.postForObject(DEXRT_MULTIDEX_OFFERS_ENDPOINT,
                entity, MultiDexResponseOffers.class);

        return multiDexResponseOffers != null ? multiDexResponseOffers.getOffers() : null;
    }
}
