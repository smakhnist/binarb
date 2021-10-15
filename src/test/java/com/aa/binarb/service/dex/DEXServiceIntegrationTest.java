package com.aa.binarb.service.dex;


import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.support.HealthMonitor;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;


@Disabled
public class DEXServiceIntegrationTest extends OffSpringBootTest {

    @Autowired
    DEXService dexService;

    @Autowired
    DEXPriceService dexPriceService;

    @Test
    @Disabled
    public void testTokenPrice() {
        DexPriceResponse pancakeResult = dexPriceService.bidPrice("0x857B222Fc79e1cBBf8Ca5f78CB133d1b7CF34BBd", "BUSD", 10000);
        System.out.println(pancakeResult);
    }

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
        SwapResponse pancakeSwapResult = dexService.swap("0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c", "0xe9e7cea3dedca5984780bafc599bd69add087d56", 0.01, 3.3,30,
                600000, null);
        System.out.println(pancakeSwapResult);
    }


    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public DEXPriceServiceImpl dexPriceService() {return new DEXPriceServiceImpl(restCallerService(), healthMonitor());}

        @Bean
        public DEXServiceImpl dexService() {
            return new DEXServiceImpl(restCallerService());
        }

        @Bean
        public HealthMonitor healthMonitor() {
            return new HealthMonitor();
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
