package com.aa.binarb.domain.transaction;

import com.aa.binarb.repository.SwapPositionRepository;

import java.io.Serializable;

public interface TransactionFinishedHandler extends Serializable {
    TransactionFinishedHandler VOID_HANDLER = (swapPositionRepository, swapTransaction) -> { };
    void onFinish(SwapPositionRepository swapPositionRepository, SwapTransaction swapTransaction);
}
