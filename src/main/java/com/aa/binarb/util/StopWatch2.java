package com.aa.binarb.util;

import java.util.concurrent.TimeUnit;

import org.apache.commons.lang3.time.StopWatch;

public class StopWatch2 {
    private final StopWatch stopWatch;

    public StopWatch2() {
        stopWatch = new StopWatch();
        stopWatch.start();
    }

    public long stop() {
        if (!stopWatch.isStopped()) {
            stopWatch.stop();
        }
        return stopWatch.getTime(TimeUnit.MILLISECONDS);
    }
}
