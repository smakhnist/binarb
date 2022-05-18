package com.aa.binarb.service.dex;


import com.aa.binarb.component.RestCaller;
import com.aa.binarb.junit.OffSpringBootTest;

import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.dex.dto.TransferResponse;
import com.aa.binarb.service.support.HealthMonitor;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.List;


@Disabled
public class DEXServiceIntegrationTest extends OffSpringBootTest {

    @Autowired
    DEXService dexService;

    @Test
    @Disabled
    public void testTokenInfo() {
        TokenInfoResponse result = dexService.tokenInfo("0xb7F8Cd00C5A06c0537E2aBfF0b58033d02e5E094");
        System.out.println(result);
    }

    @Test
    @Disabled
    public void testSwap() {
        // bnb to busd
        List<String> path = Arrays.asList("0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c", "0xe9e7cea3dedca5984780bafc599bd69add087d56");
        SwapResponse pancakeSwapResult = dexService.swap("0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c", "0xe9e7cea3dedca5984780bafc599bd69add087d56", 0.01, 3.3,"0x10ED43C718714eb63d5aA57B78B54704E256024E", 30,
                600000, null, path);
        System.out.println(pancakeSwapResult);
    }

    @Test
    public void transferTest() {
        TransferResponse transferResponse = dexService.transfer("0xDc883F2352c8ce9aecB8" +
                        "8BEB68194830736d109c",
                "0x3910db0600ea925f63c36ddb1351ab6e2c6eb102", 0.1, 600000, 5);

        System.out.println(transferResponse);
    }



    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public DexNodeSelector dexNodeSelector() {
            return new DexNodeSelector(restCallerService());
        }

        @Bean
        public DEXServiceImpl dexService() {
            return new DEXServiceImpl(restCallerService(), dexNodeSelector());
        }

        @Bean
        public HealthMonitor healthMonitor() {
            return new HealthMonitor();
        }

        @Bean
        public RestCaller restCallerService() {
            return new RestCaller(restTemplate());
        }

        @Bean
        public RestTemplate restTemplate() {
            return new RestTemplate();
        }
    }
}
