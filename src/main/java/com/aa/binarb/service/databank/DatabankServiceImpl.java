package com.aa.binarb.service.databank;


import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.databank.dto.DatabankCurrentResponse;
import com.aa.binarb.util.NetUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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

    public DatabankCurrentResponse current(String instrument) {
        String url = NetUtil.buildUrl(DATABANK_ENDPOINT, "current", instrument);

        String stringResponse = restCallerService.callForObject(url, HttpMethod.GET, new HttpHeaders(), mapOf("apikey", API_KEY), String.class);
        List<DatabankCurrentResponse> databankCurrentResponse;
        try {
            databankCurrentResponse = OBJECT_MAPPER.readValue(stringResponse, new TypeReference<List<DatabankCurrentResponse>>() {});
        }catch (JsonProcessingException e) {
            throw new IllegalStateException("Error processing json", e);
        }

        return databankCurrentResponse.get(0);
    }
}
