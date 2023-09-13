package com.aa.binarb.service.priceaggregator;

import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.binarb.util.ThreadUtil;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Disabled
public class PriceAggregatorTestMain  extends OnSpringBootTest {

    @Autowired
    PriceAggregatorService priceAggregatorService;

    @Test
    @Disabled
    public void testPriceAggregator() {
        priceAggregatorService.subscribe((pair, exchange, databankQuote) -> {
            System.out.println(exchange);
            System.out.println(databankQuote);
        });

        ThreadUtil.safeSleep(5000);
    }
}
