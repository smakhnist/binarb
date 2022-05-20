package com.aa.binarb.util;

import java.util.concurrent.atomic.AtomicLong;

import lombok.Getter;

@Getter
public class CurrMaxAvg {
    private AtomicLong max;
    private AtomicLong current;
    private AtomicAverage avg;

    public void add(long value) {
        current.set(value);
        max.accumulateAndGet(value, Math::max);
        avg.addAngGet(value);
    }

    public void reset() {
        max.set(0);
        current.set(0);
        avg.reset();
    }
}
