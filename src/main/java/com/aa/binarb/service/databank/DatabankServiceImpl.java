package com.aa.binarb.service.databank;


import java.util.Base64;
import java.util.Map;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DatabankServiceImpl implements DatabankService {

    @Value("${databank.getLastQuote.endpoint}")
    private String DATABANK_GET_LAST_ENDPOINT;

    @Value("${databank.getAllLastQuotes.endpoint}")
    private String DATABANK_GET_ALL_ENDPOINT;

    @Value("${databank.authorization}")
    private String DATABANK_AUTHORIZATION;

    private final RestCaller restCaller;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private HttpHeaders headers;

    @PostConstruct
    private void postConstruct() {
        String encodedAuthorization = Base64.getEncoder().encodeToString((DATABANK_AUTHORIZATION).getBytes());
        headers = new HttpHeaders();
        headers.setBasicAuth(encodedAuthorization);

        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }


    public DatabankQuote lastQuote(String instrument) {
        return restCaller.callForObject(DATABANK_GET_LAST_ENDPOINT, HttpMethod.GET, headers, Map.of("instrument", instrument), DatabankQuote.class);
    }

    @Override
    public Map<String, DatabankQuote> lastQuotes() {
        Map<String, Object> quotes = restCaller.callForObject(DATABANK_GET_ALL_ENDPOINT, HttpMethod.GET, headers, Map.of(), Map.class);
        return OBJECT_MAPPER.convertValue(quotes, new TypeReference<>() {
        });
    }
}
