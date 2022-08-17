package com.aa.binarb.service.blockchain.domain;

import lombok.Getter;

public enum SwapMethod {
    SWAP_DIRECT(false),
    SWAP_BY_CONTRACT(true),
    SWAP_CYCLE_BY_CONTRACT(true);

    @Getter
    private final boolean isContract;

    SwapMethod(boolean isContract) {
        this.isContract = isContract;
    }
}
