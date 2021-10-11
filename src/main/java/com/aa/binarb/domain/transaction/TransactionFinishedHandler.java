package com.aa.binarb.domain.transaction;

import java.io.Serializable;

import com.aa.binarb.repository.SwapPositionRepository;

public interface TransactionFinishedHandler extends Serializable {
    TransactionFinishedHandler VOID_HANDLER = (swapPositionRepository, swapTransaction) -> { };
    void onFinish(SwapPositionRepository swapPositionRepository, SwapTransaction swapTransaction);
}
