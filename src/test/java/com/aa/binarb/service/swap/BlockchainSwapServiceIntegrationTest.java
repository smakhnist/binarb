package com.aa.binarb.service.swap;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.dex.DEXServiceImpl;
import com.aa.binarb.service.dex.DexNodeSelector;
import com.aa.ira.notifier.TelegramSender;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.List;

@DataMongoTest
@Disabled
public class BlockchainSwapServiceIntegrationTest extends OffSpringBootTest {

    @Autowired
    BlockchainSwapService blockchainSwapService;

    @Autowired
    SwapTransactionRepository swapTransactionRepository;

    @Autowired
    SwapPositionRepository swapPositionRepository;


    @Test
    @Disabled
    public void testSwap() throws Exception{
        List<String> path = Arrays.asList("0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c", "0xe9e7cea3dedca5984780bafc599bd69add087d56");
        blockchainSwapService.swap("11", "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c",
                "0xe9e7cea3dedca5984780bafc599bd69add087d56", "BNBBUSD", "0x10ED43C718714eb63d5aA57B78B54704E256024E", 0.01, 3.1, null, path,TransactionType.ENTRY, TransactionFinishedHandler.VOID_HANDLER);
        Thread.sleep(10000);
    }


    @TestConfiguration
    static class StaticTestConfiguration {
        @Autowired
        private MongoTemplate mongoTemplate;

        @Bean
        public BlockchainSwapService pancakeExchangeSwapService() {
            return new BlockchainSwapService(swapTransactionRepository, swapPositionRepository, DEXService(), telegramSender());
        }

        @Bean
        public TelegramSender telegramSender() {
            return new TelegramSender();
        }

        @Bean
        public DexNodeSelector dexNodeSelector() {
            return new DexNodeSelector(restCallerService());
        }

        @Bean
        public DEXServiceImpl DEXService() {
            return new DEXServiceImpl(restCallerService(), dexNodeSelector());
        }

        @Autowired
        public SwapTransactionRepository swapTransactionRepository;

        @Autowired
        public SwapPositionRepository swapPositionRepository;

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
