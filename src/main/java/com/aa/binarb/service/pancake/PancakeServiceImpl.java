package com.aa.binarb.service.pancake;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.pancake.dto.PancakeTokenResponse;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.Collections;


@Service
@RequiredArgsConstructor
public class PancakeServiceImpl implements PancakeService {

    private final RestCallerService restCallerService;
    private HttpHeaders httpHeaders;

    @Value("${pancake.api.endpoint}")
    private String API_ENDPOINT;

    @PostConstruct
    private void postConstruct(){
        httpHeaders = new HttpHeaders();
        httpHeaders.add(HttpHeaders.USER_AGENT, "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/89.0.4389.90 Safari/537.36 Edg/89.0.774.63");
    }

    public PancakeTokenResponse token(String tokenId) {
        String url = NetUtil.buildUrl(API_ENDPOINT, "tokens", tokenId);
        return restCallerService.callForObject(url, HttpMethod.GET, httpHeaders, Collections.emptyMap(), PancakeTokenResponse.class);
    }

}
