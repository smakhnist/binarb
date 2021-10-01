package com.aa.binarb.service.pancake;


import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.pancake.dto.PancakePriceResponse;
import com.aa.binarb.service.pancake.dto.PancakeSwapResponse;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.pancake.dto.TokenInfoResponse;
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
    public void testTokenPrice() {
        PancakePriceResponse pancakeResult = pancakeService.askPrice("0x13616F44Ba82D63c8C0DC3Ff843D36a8ec1c05a9", "WBNB");
        System.out.println(pancakeResult);
        pancakeResult = pancakeService.bidPrice("0x13616F44Ba82D63c8C0DC3Ff843D36a8ec1c05a9", "WBNB");
        System.out.println(pancakeResult);
    }

    @Test
    @Disabled
    public void testTokenInfo() {
        TokenInfoResponse result = pancakeService.tokenInfo("0xb7F8Cd00C5A06c0537E2aBfF0b58033d02e5E094");
        System.out.println(result);
    }

    @Test
    @Disabled
    public void testSwap() {
        // bnb to busd
        PancakeSwapResponse pancakeSwapResult = pancakeService.swap("0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c", "0xe9e7cea3dedca5984780bafc599bd69add087d56", 0.01, 3.3,30,
                1, 600000, 0.000000006);
        System.out.println(pancakeSwapResult);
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
