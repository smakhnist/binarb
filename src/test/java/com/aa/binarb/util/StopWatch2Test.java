package com.aa.binarb.util;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class StopWatch2Test {
    @Test
    public void testStopwatch() {
        StopWatch2 stopWatch2 = new StopWatch2();
            try {
                Thread.sleep(110);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        long time = stopWatch2.stop();
        Assertions.assertTrue(time > 100);
        Assertions.assertTrue(time < 200);
        Assertions.assertEquals(time, stopWatch2.stop());
    }
}
