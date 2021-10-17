package com.aa.binarb.util;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class AtomicAverageTest {
    @Test
    public void test(){
        AtomicAverage atomicAverage = new AtomicAverage();
        atomicAverage.addAngGet(1);
        atomicAverage.addAngGet(2);
        atomicAverage.addAngGet(3);
        Assertions.assertEquals(2.0, atomicAverage.get());
        atomicAverage.addAngGet(4);
        atomicAverage.addAngGet(5);
        Assertions.assertEquals(3.0, atomicAverage.get());
    }
}
