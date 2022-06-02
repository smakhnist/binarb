package com.aa.binarb.domain.transaction.handler;

import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.repository.SwapPositionRepository;

public class VoidPositionStatusHandler implements TransactionFinishedHandler {
    @Override
    public void onFinish(SwapPositionRepository swapPositionRepository, SwapTransaction swapTransaction) {

    }
}
