package com.aa.binarb.util;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class AtomicAverageTest {
    @Test
    public void test() throws InterruptedException {
        for (int i=0;i<20; ++i){
            AtomicAverage atomicAverage = new AtomicAverage();
            testIteration(atomicAverage);
            System.out.println("atomicAverage: " + atomicAverage.get());
            Assertions.assertTrue(Math.abs(3.0 - atomicAverage.get()) < 0.01);
        }
    }

    public void testIteration(AtomicAverage atomicAverage) throws InterruptedException {
        int TOTAL_ITERATIONS = 100000;
        CountDownLatch countDownLatch = new CountDownLatch(TOTAL_ITERATIONS);
        Executor executor = Executors.newFixedThreadPool(10);
        for (int i = 0; i < TOTAL_ITERATIONS; ++i) {
            executor.execute(() -> {
                atomicAverage.addAngGet(1);
                atomicAverage.addAngGet(2);
                atomicAverage.addAngGet(3);
                atomicAverage.addAngGet(4);
                atomicAverage.addAngGet(5);
                countDownLatch.countDown();
            });
        }
        countDownLatch.await();
    }
}
