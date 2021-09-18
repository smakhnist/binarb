package com.aa.com.aa.binarb.service.pancake;


import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.service.pancake.PancakeServiceImpl;
import com.aa.binarb.service.pancake.dto.PancakeResponse;
import com.aa.com.aa.binarb.jinut.OffSpringBootTest;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;



public class PancakeServiceIntegrationTest extends OffSpringBootTest {

    @Autowired
    PancakeService pancakeService;

    @Test
    @Disabled
    public void testToken() {
        PancakeResponse pancakeResult = pancakeService.price("0x5f0Da599BB2ccCfcf6Fdfd7D81743B6020864350", "BUSD");
        System.out.println(pancakeResult);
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
