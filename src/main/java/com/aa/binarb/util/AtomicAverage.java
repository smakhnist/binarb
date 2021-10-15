package com.aa.binarb.util;

import java.util.concurrent.atomic.AtomicReference;

import lombok.AllArgsConstructor;

public class AtomicAverage {
    @AllArgsConstructor
    private static class AvgObject{
        double avg;
        int n;
    }

    private final AtomicReference<AvgObject> avgObject = new AtomicReference<>(new AvgObject(0.0, 0));

    public double addAngGet(double d){
        return avgObject.accumulateAndGet(null, (avgObject, avgObject2) -> {
            avgObject.avg = avgObject.n / (avgObject.n + 1.0) * avgObject.avg + d / (avgObject.n + 1);
            avgObject.n = avgObject.n + 1;
            return avgObject;
        }).avg;
    }

    public double get() {
        return avgObject.get().avg;
    }

    public void reset(){
        avgObject.set(new AvgObject(0.0, 0));
    }
}
