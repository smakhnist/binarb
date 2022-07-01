package com.aa.binarb.util;

import lombok.AllArgsConstructor;

import java.util.concurrent.atomic.AtomicReference;

public class AtomicAverage {
    @AllArgsConstructor
    private static class AvgObject{
        double currAvg;
        int nextN;
    }

    private final AtomicReference<AvgObject> avgObject = new AtomicReference<>(new AvgObject(0.0, 0));

    public double addAngGet(double d){
        return avgObject.accumulateAndGet(null, (avgObject, avgObject2) -> {
            double currAvgChunk = (avgObject.nextN * avgObject.currAvg + d) / (avgObject.nextN + 1);
            return new AvgObject(currAvgChunk, avgObject.nextN > 10000 ? 1000 : avgObject.nextN + 1);
        }).currAvg;
    }

    public double get() {
        return avgObject.get().currAvg;
    }

    public void reset(){
        avgObject.set(new AvgObject(0.0, 0));
    }
}
