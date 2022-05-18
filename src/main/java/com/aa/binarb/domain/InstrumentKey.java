package com.aa.binarb.domain;

import lombok.Data;

@Data
public class InstrumentKey {
    private final String pair;
    private final DexInfo dex;

    public String toString() {
        return dex.name() + ":" + pair;
    }
}
