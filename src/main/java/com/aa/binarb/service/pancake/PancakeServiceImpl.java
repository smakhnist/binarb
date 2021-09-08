package com.aa.binarb.service.pancake;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.pancake.dto.PancakeResponse;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;


@Service
@RequiredArgsConstructor
public class PancakeServiceImpl implements PancakeService {

    private final RestCallerService restCallerService;

    @Value("${pancake.service.endpoint}")
    private String SERVICE_ENDPOINT;


    public PancakeResponse price(String tokenId, String currency) {
        String url = NetUtil.buildUrl(SERVICE_ENDPOINT, "price");

        Map<String, Object> params = new HashMap<>();
        params.put("token_id", tokenId);
        params.put("currency", currency);

        return restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, PancakeResponse.class);
    }

}
