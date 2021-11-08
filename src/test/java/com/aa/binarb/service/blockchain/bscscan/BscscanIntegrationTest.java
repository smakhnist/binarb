package com.aa.binarb.service.blockchain.bscscan;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.TransactionCoreInfo;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.DEXServiceImpl;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

@Disabled
public class BscscanIntegrationTest extends OffSpringBootTest {
    private static final String TRANSACTION_HASH = "0x571a8694c486f2c4eb44f1402d16349c981bbd68323797c7b8a33409ad8dc240";

    @Autowired
    private BscscanService bscscanService;

    @Autowired
    private BscscanCoreInfoBuilder bscscanCoreInfoBuilder;

    @Test
    @Disabled
    public void test() {
        GetTransactionByHashResponse transactionByHashResponse = bscscanService.getTransactionByHash(TRANSACTION_HASH);
        GetTransactionReceiptResponse transactionReceiptResponse = bscscanService.getTransactionReceipt(TRANSACTION_HASH);

        TransactionCoreInfo transactionCoreInfo = bscscanCoreInfoBuilder.build(transactionByHashResponse.getResult(), transactionReceiptResponse.getResult(), 0);

        System.out.println(transactionCoreInfo);
    }

    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public DEXService dexService() {return new DEXServiceImpl(restCallerService());
        }
        @Bean
        public BscscanCoreInfoBuilder bscscanCoreInfoBuilder() {return new BscscanCoreInfoBuilder(dexService());}
        @Bean
        public BscscanService bscscanService() {
            return new BscscanService(restCallerService());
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
