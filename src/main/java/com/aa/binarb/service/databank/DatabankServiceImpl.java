package com.aa.binarb.service.databank;


import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.util.NetUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import java.util.List;

import static com.aa.binarb.util.CollectionUtil.mapOf;

@Service
@RequiredArgsConstructor
public class DatabankServiceImpl implements DatabankService {

    private static final String API_KEY = "73034021-0EBC-493D-8A00-E0F138111F41";

    @Value("${databank.endpoint}")
    private String DATABANK_ENDPOINT;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final RestCallerService restCallerService;

    public DatabankQuote latest(String instrument) {
        String url = NetUtil.buildUrl(DATABANK_ENDPOINT, "latest", instrument);

        String stringResponse = restCallerService.callForObject(url, HttpMethod.GET, new HttpHeaders(), mapOf("apikey", API_KEY, "limit", 1), String.class);
        List<DatabankQuote> databankCurrentResponse;
        try {
            databankCurrentResponse = OBJECT_MAPPER.readValue(stringResponse, new TypeReference<List<DatabankQuote>>() {});
        }catch (JsonProcessingException e) {
            throw new IllegalStateException("Error processing json", e);
        }

        return databankCurrentResponse.get(0);
    }
}
