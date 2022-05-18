package com.aa.ira.common.ntp;

import lombok.extern.slf4j.Slf4j;

import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Created by smakhnist on 10.01.2018.
 */
@Slf4j
public class NtpDateProvider {
    static Long lastOffset = null;
    private static final ReentrantReadWriteLock _RW_LOCK = new ReentrantReadWriteLock();
    private static final Lock R_LOCK = _RW_LOCK.readLock();
    private static final Lock W_LOCK = _RW_LOCK.writeLock();
    private static long prevOffset = 0;
    private static long diffOffset = 0;
    private static long offsetLastChangeTime = 0;

    private NtpDateProvider() {
    }

    public static void initialize() throws NtpException {
        initialize(1, TimeUnit.MINUTES);
    }

    synchronized static void initialize(int delay, TimeUnit timeUnit) throws NtpException {
        if (lastOffset == null) {
            // initialize offset first time
            lastOffset = NTPUtils.getOffset();

            ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();
            Thread thread = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        long offset = NTPUtils.getOffset();
                        try {
                            W_LOCK.lock();
                            prevOffset = lastOffset;
                            lastOffset = offset;
                            diffOffset = prevOffset - lastOffset;
                            offsetLastChangeTime = System.currentTimeMillis();
                        } finally {
                            W_LOCK.unlock();
                        }
                    } catch (NtpException e) {
                        log.warn("Exception getting new ntp offset value", e);
                    }
                }
            });
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            scheduledExecutorService.scheduleAtFixedRate(thread, delay, delay, timeUnit);
        }
    }

    public static long getAsLong() {
        if (lastOffset == null) {
            log.warn("It's highly recommended specifically call NtpDateProvider.initialize() before using it");
            try {
                initialize();
            } catch (NtpException e) {
                throw new IllegalStateException("Exception getting an initial ntp offset value");
            }
        }
        try {
            R_LOCK.lock();
            long currentTimeMillis = System.currentTimeMillis();
            if (currentTimeMillis - offsetLastChangeTime < diffOffset) { // < or <=0 doesn't matter. will produce same value
                return offsetLastChangeTime + prevOffset;
            } else {
                return currentTimeMillis + lastOffset;
            }
        } finally {
            R_LOCK.unlock();
        }
    }

    public static Date getAsDate() {
        return new Date(getAsLong());
    }
}
