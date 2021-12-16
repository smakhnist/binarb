package com.aa.binarb.service.transfer;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.transfer.dto.TransferResponse;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

@Disabled
public class TransferServiceTest extends OffSpringBootTest {
    @Autowired
    BlockchainTransferService transferService;

    @Test
    public void transferTest() {
        TransferResponse transferResponse = transferService.transfer("0xDc883F2352c8ce9aecB88BEB68194830736d109c",
                "0x3910db0600ea925f63c36ddb1351ab6e2c6eb102", 0.1);

        System.out.println(transferResponse);
    }

    @TestConfiguration
    static class StaticTestConfiguration {
        @Bean
        public BlockchainTransferService transferService() {
            return new BlockchainTransferService(restCallerService());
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
