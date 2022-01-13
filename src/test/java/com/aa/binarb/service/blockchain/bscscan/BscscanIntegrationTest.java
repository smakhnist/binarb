package com.aa.binarb.service.blockchain.bscscan;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.SwapCoreInfo;
import com.aa.binarb.service.blockchain.bscscan.dto.TransferCoreInfo;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.DEXServiceImpl;
import com.aa.binarb.service.dex.DexNodeSelector;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

@Disabled
public class BscscanIntegrationTest extends OffSpringBootTest {

    @Autowired
    private BscscanService bscscanService;

    @Autowired
    private BscscanSwapCoreInfoBuilder bscscanSwapCoreInfoBuilder;

    @Autowired
    private BscscanTransferCoreInfoBuilder bscscanTransferCoreInfoBuilder;

    @Test
    @Disabled
    public void testSwap() {
        String transactionHash = "0x7db1c43b0b50b20a2e03e5a49578da1bf36e98ad9f637f4f52513eaa8f560d20";

        GetTransactionByHashResponse transactionByHashResponse = bscscanService.getTransactionByHash(transactionHash);
        GetTransactionReceiptResponse transactionReceiptResponse = bscscanService.getTransactionReceipt(transactionHash);

        SwapCoreInfo swapCoreInfo = bscscanSwapCoreInfoBuilder.build(transactionByHashResponse.getResult(), transactionReceiptResponse.getResult(), 0);

        System.out.println(swapCoreInfo);
    }

    @Test
    @Disabled
    public void testTransfer() {
        String transactionHash = "0x14118d9dd09312ef1870ccb87892be91bee96e5811f8abfa349b779ceb3a6fea";

        GetTransactionByHashResponse transactionByHashResponse = bscscanService.getTransactionByHash(transactionHash);
        GetTransactionReceiptResponse transactionReceiptResponse = bscscanService.getTransactionReceipt(transactionHash);

        TransferCoreInfo transferCoreInfo = bscscanTransferCoreInfoBuilder.build(transactionByHashResponse.getResult(), transactionReceiptResponse.getResult(), 0);

        System.out.println(transferCoreInfo);
    }

    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public DexNodeSelector dexNodeSelector(){
            return new DexNodeSelector(restCallerService());
        }

        @Bean
        public DEXService dexService() {return new DEXServiceImpl(restCallerService(), dexNodeSelector());
        }
        @Bean
        public BscscanSwapCoreInfoBuilder bscscanSwapCoreInfoBuilder() {return new BscscanSwapCoreInfoBuilder(dexService());}

        @Bean
        public BscscanTransferCoreInfoBuilder bscscanTransferCoreInfoBuilder() {return new BscscanTransferCoreInfoBuilder(dexService());}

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
