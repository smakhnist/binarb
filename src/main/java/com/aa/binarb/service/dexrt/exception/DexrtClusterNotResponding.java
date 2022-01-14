package com.aa.binarb.service.dexrt.exception;

import java.util.List;

public class DexrtClusterNotResponding extends RuntimeException {
    public DexrtClusterNotResponding(List<String> instances) {
        super(String.format("None of dexrt instances %s are responding", instances));
    }
}
