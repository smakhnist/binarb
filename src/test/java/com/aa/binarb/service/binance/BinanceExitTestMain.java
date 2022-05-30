package com.aa.binarb.service.binance;

import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.ira.pure.execution.api.ExchangeRequest;
import com.aa.ira.pure.execution.api.OrderSide;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestTemplate;

import java.util.Objects;

@Disabled
public class BinanceExitTestMain extends OnSpringBootTest {

    @Value("${ira.pure.execution.binance.exchangeAcknowledgmentEndpoint}")
    private String exchangeAcknowledgmentEndpoint;

    @Value("${ira.pure.execution.binance.endpoint}")
    private String pureExecutionEndpoint;

    @Autowired
    private RestTemplate restTemplate;

    @Test
    @Disabled
    public void testExit() {
        ExchangeRequest exchangeRequest = ExchangeRequest.builder()
                .requestId("test1")
                .instrument("ALICEBNB")
                .quantity(10.17)
                .side(OrderSide.SELL)
                .responseEndpoint(exchangeAcknowledgmentEndpoint)
                .build();



        HttpHeaders headers = new HttpHeaders();
        headers.set("Content-Type", "application/json");

        HttpEntity<ExchangeRequest> request = new HttpEntity<>(exchangeRequest, headers);

        String orderId = restTemplate.postForObject(pureExecutionEndpoint, request, String.class);
        System.out.println(orderId);
    }


}
