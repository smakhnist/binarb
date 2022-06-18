package com.aa.binarb.service.dex;


import com.aa.binarb.component.RestCaller;
import com.aa.binarb.junit.OffSpringBootTest;

import com.aa.binarb.service.blockchain.BlockchainUtils;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.blockchain.dto.TransferResponse;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.util.DecimalUtil;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.web3j.utils.Convert;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;


@Disabled
public class DEXServiceIntegrationTest extends OffSpringBootTest {


    @Test
    @Disabled
    public void testSwap() {
        // bnb to busd
        BigInteger bigInteger = BlockchainUtils.toWei(1.23456789, 6);

        BigDecimal bigDecimal = Convert.toWei("1.23456789", Convert.Unit.MWEI);

        System.out.println(bigInteger.toString());
        System.out.println(bigDecimal.toString());

        System.out.println("11");
    }

    @Test
    public void transferTest() {
//        TransferResponse transferResponse = dexService.transfer("0xDc883F2352c8ce9aecB8" +
//                        "8BEB68194830736d109c",
//                "0x3910db0600ea925f63c36ddb1351ab6e2c6eb102", 0.1, 600000, 5);
//
//        System.out.println(transferResponse);
    }



//    @TestConfiguration
//    static class StaticTestConfiguration {
//        @Bean
//        public DexNodeSelector dexNodeSelector() {
//            return new DexNodeSelector(restCallerService());
//        }
//
//        @Bean
//        public DEXServiceImpl dexService() {
//            return new DEXServiceImpl(restCallerService(), dexNodeSelector());
//        }
//
//        @Bean
//        public HealthMonitor healthMonitor() {
//            return new HealthMonitor();
//        }
//
//        @Bean
//        public RestCaller restCallerService() {
//            return new RestCaller(restTemplate());
//        }
//
//        @Bean
//        public RestTemplate restTemplate() {
//            return new RestTemplate();
//        }
//    }
}
