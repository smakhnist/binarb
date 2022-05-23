package com.aa.binarb.util;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ThreadUtil {
    public static void safeSleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            log.info("InterruptedException: ", e);
        }
    }

    // copy paste of Executors.newFixedThreadPool in order to have an access to queue (size)
    public static ThreadPoolExecutor newFixedThreadPoolExposed(int nThreads) {
        return new ThreadPoolExecutor(nThreads, nThreads,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<Runnable>());
    }

    public static ThreadPoolExecutor newSingleThreadExecutorExposed() {
        return newFixedThreadPoolExposed(1);
    }
}
