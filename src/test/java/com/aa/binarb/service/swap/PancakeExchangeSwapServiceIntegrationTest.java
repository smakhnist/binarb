package com.aa.binarb.service.swap;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.domain.TransactionFinishedHandler;
import com.aa.binarb.domain.TransactionType;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.pancake.PancakeServiceImpl;
import com.aa.ira.notifier.TelegramSender;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.client.RestTemplate;

@DataMongoTest
public class PancakeExchangeSwapServiceIntegrationTest extends OffSpringBootTest {

    @Autowired
    PancakeExchangeSwapService pancakeExchangeSwapService;

    @Autowired
    SwapTransactionRepository swapTransactionRepository;


    @Test
    @Disabled
    public void testSwap() throws Exception{
        pancakeExchangeSwapService.swap("11", "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c",
                "0xe9e7cea3dedca5984780bafc599bd69add087d56", "BNBBUSD", 0.01, 3.1, null, TransactionType.ENTRY, TransactionFinishedHandler.VOID_HANDLER);
        Thread.sleep(10000);
    }


    @TestConfiguration
    static class StaticTestConfiguration {
        @Autowired
        private MongoTemplate mongoTemplate;

        @Bean
        public PancakeExchangeSwapService pancakeExchangeSwapService() {
            return new PancakeExchangeSwapService(swapTransactionRepository, pancakeService(), telegramSender());
        }

        @Bean
        public TelegramSender telegramSender() {
            return new TelegramSender();
        }

        @Bean
        public PancakeServiceImpl pancakeService() {
            return new PancakeServiceImpl(restCallerService());
        }

        @Autowired
        public SwapTransactionRepository swapTransactionRepository;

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
