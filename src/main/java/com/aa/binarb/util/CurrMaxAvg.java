package com.aa.binarb.util;

import java.util.concurrent.atomic.AtomicLong;

import lombok.Getter;

@Getter
public class CurrMaxAvg {
    private final AtomicLong max = new AtomicLong();
    private final AtomicLong current = new AtomicLong();
    private final AtomicAverage avg = new AtomicAverage();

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
