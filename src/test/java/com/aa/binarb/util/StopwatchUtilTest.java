package com.aa.binarb.util;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class StopwatchUtilTest {
    @Test
    public void testStopwatch() {
        Pair<String, Long> swResult = StopwatchUtil.stopwatchWithResult(() -> {
            try {
                Thread.sleep(110);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            return "Hello World";
        });
        Assertions.assertEquals("Hello World", swResult.getLeft());
        Assertions.assertTrue(swResult.getRight() > 100);
        Assertions.assertTrue(swResult.getRight() < 200);
    }
}
