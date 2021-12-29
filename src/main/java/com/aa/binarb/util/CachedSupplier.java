package com.aa.binarb.util;

import java.util.function.Supplier;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class CachedSupplier<T> {
    private final Supplier<T> supplier;
    private final long cacheLifeMillis;

    private long lastSupplierRetrievalTime = 0;
    private T cacheValue;

    public T get() {
        if (System.currentTimeMillis() - lastSupplierRetrievalTime > cacheLifeMillis) {
            T value = supplier.get();
            lastSupplierRetrievalTime = System.currentTimeMillis();
            cacheValue = value;
            return value;
        } else {
            return cacheValue;
        }
    }
}
