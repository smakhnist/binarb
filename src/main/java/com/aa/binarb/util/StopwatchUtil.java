package com.aa.binarb.util;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.apache.commons.lang3.time.StopWatch;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.apache.commons.lang3.tuple.Pair;

public class StopwatchUtil {
    public static <T> Pair<T, Long> stopwatchWithResult(Supplier<T> executable) {
        StopWatch stopWatch = new StopWatch();
        stopWatch.start();
        T result = executable.get();
        stopWatch.stop();
        return new ImmutablePair<>(result, stopWatch.getTime(TimeUnit.MILLISECONDS));
    }

    public static <T> long stopwatch(Runnable executable) {
        return stopwatchWithResult(() -> {
            executable.run();
            return null;
        }).getRight();
    }
}
