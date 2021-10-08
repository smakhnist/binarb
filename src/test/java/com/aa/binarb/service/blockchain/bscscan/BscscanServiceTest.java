package com.aa.binarb.service.blockchain.bscscan;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.blockchain.bscscan.dto.BnbPricePriceResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetStatusResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResponse;
import com.aa.ira.common.properties.ResourceLoadUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import static com.aa.binarb.junit.JunitUtil.assertBetween;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class BscscanServiceTest extends OffSpringBootTest {
    public static final String TEST_TX_HASH = "0x608f9344478e83d9189a8a0390764731bb8b71249f67bc907410e270f7234931";

    @Autowired
    private BscscanService bscscanService;

    @Test
    public void testGetTransactionStatus() {
        GetStatusResponse response = bscscanService.getTransactionStatus(TEST_TX_HASH);
        assertJsonEquals("/bscscan/getstatus.json", response);
    }

    @Test
    public void testGetTransactionByHash() {
        GetTransactionByHashResponse response = bscscanService.getTransactionByHash(TEST_TX_HASH);
        assertJsonEquals("/bscscan/eth_getTransactionByHash.json", response);
    }

    @Test
    public void testGetTransactionReceipt() {
        GetTransactionReceiptResponse response = bscscanService.getTransactionReceipt(TEST_TX_HASH);
        assertJsonEquals("/bscscan/eth_getTransactionReceipt.json", response);
    }

    @Test
    public void testBnbPrice() {
        BnbPricePriceResponse response = bscscanService.getBnbPrice();
        assertEquals("1", response.getStatus());
        assertEquals("OK", response.getMessage());
        assertBetween(Double.parseDouble(response.getResult().getEthusd()), 50, 1000); // bnb/usd price is between 50 and 1000
    }

    private void assertJsonEquals(String resource, Object object) {
        try (InputStream resourceStream = ResourceLoadUtil.load(resource)) {
            ObjectMapper objectMapper = new ObjectMapper();
            assertEquals(objectMapper.readTree(resourceStream), objectMapper.readTree(objectMapper.writeValueAsString(object)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @TestConfiguration
    static class StaticTestConfiguration {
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
