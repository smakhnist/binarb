package com.aa.binarb.service.bscscan;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.jinut.OffSpringBootTest;
import com.aa.binarb.service.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.bscscan.dto.GetTransactionReceiptResponse;
import com.aa.binarb.service.bscscan.dto.TransactionCoreInfo;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.service.pancake.PancakeServiceImpl;
import com.aa.binarb.service.pancake.dto.TokenInfo;
import com.aa.binarb.service.pancake.dto.TokenInfoResponse;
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

import java.io.IOException;
import java.math.BigInteger;
import java.util.Collections;

public class BscscanCoreInfoBuilderTest extends OffSpringBootTest {
    @Autowired
    private BscscanCoreInfoBuilder bscscanCoreInfoBuilder;

    @MockBean
    PancakeServiceImpl pancakeService;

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
        GetTransactionReceiptResponse transactionReceiptResponse = objectMapper.readValue(ResourceLoadUtil.load("/bscscan/eth_getTransactionReceipt.json"), GetTransactionReceiptResponse.class);

        TransactionCoreInfo transactionCoreInfo = bscscanCoreInfoBuilder.build(transactionByHashResponse.getResult(), transactionReceiptResponse.getResult(), BNB_USD_PRICE);

        Assertions.assertEquals(new BigInteger("5000000000"), transactionCoreInfo.getGasPrice());
        Assertions.assertEquals(new BigInteger("600000"), transactionCoreInfo.getGas());
        Assertions.assertEquals(new BigInteger("107164"), transactionCoreInfo.getGasUsed());
        Assertions.assertEquals(0.00053, transactionCoreInfo.getFee(), 0.00001);
        Assertions.assertEquals(1.0543, transactionCoreInfo.getFeeUsd(), 0.0001);


        Assertions.assertEquals("WBNB", transactionCoreInfo.getFromSymbol());
        Assertions.assertEquals("BUSD", transactionCoreInfo.getToSymbol());
        Assertions.assertEquals(0.01, transactionCoreInfo.getFromValue());
        Assertions.assertEquals(3.4609301, transactionCoreInfo.getToValue(), 0.000001);
    }

    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public BscscanCoreInfoBuilder bscscanCoreInfoBuilder() {
            return new BscscanCoreInfoBuilder(pancakeService());
        }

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
