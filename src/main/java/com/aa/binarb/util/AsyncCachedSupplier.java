package com.aa.binarb.util;

import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

@Slf4j
public class AsyncCachedSupplier<T> {
    private final Supplier<T> supplier;
    private final long cacheLifeMillis;

    private long lastSupplierRetrievalTime;
    private T cacheValue;

    public AsyncCachedSupplier(Supplier<T> supplier, long cacheLifeMillis) {
        this.supplier = supplier;
        this.cacheLifeMillis = cacheLifeMillis;

        // init the value on constructor
        cacheValue = supplier.get();
        lastSupplierRetrievalTime = System.currentTimeMillis();
    }

    public T get() {
        if (System.currentTimeMillis() - lastSupplierRetrievalTime > cacheLifeMillis) {
            new Thread(() -> {
                try {
                    cacheValue = supplier.get();
                    lastSupplierRetrievalTime = System.currentTimeMillis();
                } catch (Throwable e) {
                    log.error("Error on updating the cache value", e);
                }
            }).start();
        }
        return cacheValue;
    }
}
