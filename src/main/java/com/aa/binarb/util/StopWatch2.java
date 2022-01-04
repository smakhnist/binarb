package com.aa.binarb.util;

public class StopWatch2 {
    private long startTime;
    private boolean isStopped;
    private Long stopTime;

    public StopWatch2() {
        startTime = System.currentTimeMillis();
    }

    public long time() {
        if (!isStopped) {
            return System.currentTimeMillis() - startTime;
        } else {
            return stopTime - startTime;
        }
    }

    public long stop() {
        if (!isStopped) {
            isStopped = true;
            stopTime = System.currentTimeMillis();
        }
        return stopTime - startTime;
    }

    public void reset() {
        isStopped = false;
        startTime = System.currentTimeMillis();
        stopTime = null;
    }
}
