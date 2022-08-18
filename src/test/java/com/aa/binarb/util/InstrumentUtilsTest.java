package com.aa.binarb.util;

import com.aa.binarb.domain.InstrumentUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class InstrumentUtilsTest {

    @Test
    public void tesQuote() {
        Assertions.assertEquals("BTC", InstrumentUtil.getQuoteCurrency("DODOBTC"));
        Assertions.assertEquals("ETH", InstrumentUtil.getQuoteCurrency("PROTOETH"));
    }

    @Test
    public void testBase() {
        Assertions.assertEquals("DODO", InstrumentUtil.getBaseCurrency("DODOBTC"));
        Assertions.assertEquals("PROTO", InstrumentUtil.getBaseCurrency("PROTOETH"));
    }
}
