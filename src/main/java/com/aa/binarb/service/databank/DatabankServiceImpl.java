package com.aa.binarb.service.databank;


import java.util.Base64;
import java.util.List;
import java.util.Map;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.databank.dto.DatabankQuote;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;

@Service
@RequiredArgsConstructor
public class DatabankServiceImpl implements DatabankService {

    private static final String API_KEY = "73034021-0EBC-493D-8A00-E0F138111F41";

    @Value("${databank.endpoint}")
    private String DATABANK_ENDPOINT;

    @Value("${databank.authorization}")
    private String DATABANK_AUTHORIZATION;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final RestCallerService restCallerService;

    private HttpHeaders headers;

    @PostConstruct
    private void postConstruct() {
        String encodedAuthorization = Base64.getEncoder().encodeToString((DATABANK_AUTHORIZATION).getBytes());
        headers = new HttpHeaders();
        headers.setBasicAuth(encodedAuthorization);
    }


    public DatabankQuote lastQuote(String instrument) {
        return restCallerService.callForObject(DATABANK_ENDPOINT, HttpMethod.GET, headers, Map.of("instrument", instrument), DatabankQuote.class);
    }
}
