package com.aa.binarb.service.blockchain.bscscan;

import java.io.IOException;
import java.math.BigInteger;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.BscscanTransactionReceiptResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.SwapCoreInfo;
import com.aa.binarb.service.dex.DEXServiceImpl;
import com.aa.binarb.service.dex.DexNodeSelector;
import com.aa.binarb.service.dex.dto.TokenInfo;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.ira.common.properties.ResourceLoadUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

public class BscscanSwapCoreInfoBuilderTest extends OffSpringBootTest {
    @Autowired
    private BscscanSwapCoreInfoBuilder bscscanSwapCoreInfoBuilder;

    @MockBean
    DEXServiceImpl pancakeService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final static double BNB_USD_PRICE = 1967.67;

    /*
        https://bscscan.com/tx/0x608f9344478e83d9189a8a0390764731bb8b71249f67bc907410e270f7234931#eventlog
     */
    @Test
    public void testGetTransactionStatus() throws IOException {
        Mockito.when(pancakeService.tokenInfo("0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c")).thenAnswer(invocationOnMock -> new TokenInfoResponse(new TokenInfo(18, "WBNB"), "0", "", "0.1"));

        Mockito.when(pancakeService.tokenInfo("0xe9e7cea3dedca5984780bafc599bd69add087d56")).thenAnswer(invocationOnMock -> new TokenInfoResponse(new TokenInfo(18, "BUSD"), "0", "", "0.1"));

        GetTransactionByHashResponse transactionByHashResponse = objectMapper.readValue(ResourceLoadUtil.load("/bscscan/eth_getTransactionByHash.json"), GetTransactionByHashResponse.class);
        BscscanTransactionReceiptResponse
                transactionReceiptResponse = objectMapper.readValue(ResourceLoadUtil.load("/bscscan/eth_getTransactionReceipt.json"), BscscanTransactionReceiptResponse.class);

        SwapCoreInfo swapCoreInfo = bscscanSwapCoreInfoBuilder.build(transactionByHashResponse.getResult(), transactionReceiptResponse.getResult(), BNB_USD_PRICE);

        Assertions.assertEquals(new BigInteger("5000000000"), swapCoreInfo.getGasPrice());
        Assertions.assertEquals(new BigInteger("600000"), swapCoreInfo.getGas());
        Assertions.assertEquals(new BigInteger("107164"), swapCoreInfo.getGasUsed());
        Assertions.assertEquals(0.00053, swapCoreInfo.getFee(), 0.00001);
        Assertions.assertEquals(1.0543, swapCoreInfo.getFeeUsd(), 0.0001);


        Assertions.assertEquals("WBNB", swapCoreInfo.getFromSymbol());
        Assertions.assertEquals("BUSD", swapCoreInfo.getToSymbol());
        Assertions.assertEquals(0.01, swapCoreInfo.getFromValue());
        Assertions.assertEquals(3.4609301, swapCoreInfo.getToValue(), 0.000001);
    }

    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public BscscanSwapCoreInfoBuilder bscscanCoreInfoBuilder() {
            return new BscscanSwapCoreInfoBuilder(pancakeService());
        }

        @Bean
        public DexNodeSelector dexNodeSelector(){
            return new DexNodeSelector(restCallerService());
        }

        @Bean
        public DEXServiceImpl pancakeService() {
            return new DEXServiceImpl(restCallerService(), dexNodeSelector());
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
