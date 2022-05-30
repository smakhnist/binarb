package com.aa.binarb.service.binance;

import java.util.Objects;

import com.aa.binarb.junit.OnSpringBootTest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestTemplate;

public class BinanceDirectApiRestViaProxyTest extends OnSpringBootTest {
    @Autowired
    private RestTemplate restTemplate;
    @Autowired
    private RestTemplate binanceDirectApiRestTemplate;

    @Test
    public void testLocalCountry() {
        String content = Objects.requireNonNull(restTemplate.getForObject("https://whatismycountry.com/", String.class));
        // if runs locally or via Jenkins
        Assertions.assertTrue(content.contains("Your country is Belarus") || content.contains("Your country is Germany"));
    }

    @Test
    public void testCountryViaProxy() {
        String content = Objects.requireNonNull(binanceDirectApiRestTemplate.getForObject("https://whatismycountry.com/", String.class));
        Assertions.assertTrue(content.contains("Your country is Ukraine"));
    }
}
