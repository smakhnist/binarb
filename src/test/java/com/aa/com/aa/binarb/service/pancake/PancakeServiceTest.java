package com.aa.com.aa.binarb.service.pancake;


import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.service.pancake.PancakeServiceImpl;
import com.aa.binarb.service.pancake.dto.PancakeTokenResponse;
import com.aa.com.aa.binarb.jinut.OffSpringBootTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PancakeServiceTest extends OffSpringBootTest {

    @Autowired
    PancakeService pancakeService;

    @Test
    public void testToken() {
        PancakeTokenResponse pancakeTokenResult = pancakeService.token("0x8f0528ce5ef7b51152a59745befdd91d97091d2f");
        assertEquals(pancakeTokenResult.getData().getSymbol(), "ALPACA");
        assertTrue(pancakeTokenResult.getData().getPrice() > 0.0);
    }


    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public PancakeServiceImpl pancakeService() {
            return new PancakeServiceImpl(restCallerService());
        }

        @Bean
        public RestCallerService restCallerService() {
            return new RestCallerService(restTemplate());
        }

        @Bean
        public RestTemplate restTemplate() {
            return new RestTemplate();
        }
    }
}
