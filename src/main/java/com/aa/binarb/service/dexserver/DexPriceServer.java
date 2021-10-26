package com.aa.binarb.service.dexserver;

public interface DexPriceServer {
    void start();
    void stop();
    void stop(Runnable onStop);
}
