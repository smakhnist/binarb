package com.aa.com.aa.binarb.service.databank;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.DatabankServiceImpl;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.com.aa.binarb.jinut.OffSpringBootTest;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

import javax.xml.crypto.Data;

import static org.junit.jupiter.api.Assertions.assertTrue;

@Disabled
public class DatabankServiceIntegrationTest extends OffSpringBootTest {
    @Autowired
    DatabankService databankService;

    @Test
    public void testCurrent() {
        DatabankQuote databankQuote = databankService.latest("BINANCE:BTCUSDT");
        System.out.println(databankQuote);
        assertTrue(databankQuote.getAsk() > 0.0);
    }


    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public DatabankService databankService() {
            return new DatabankServiceImpl(restCallerService());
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
