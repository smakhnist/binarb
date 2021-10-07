package com.aa.binarb.domain.transaction.handler;

import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.domain.TransactionFinishedHandler;
import com.aa.binarb.repository.SwapPositionRepository;

public class ChangePositionStatusTransactionHandler implements TransactionFinishedHandler {
    private final PositionStatus successStatus;
    private final PositionStatus failStatus;

    public ChangePositionStatusTransactionHandler(PositionStatus successStatus, PositionStatus failStatus) {
        this.successStatus = successStatus;
        this.failStatus = failStatus;
    }

    public void onError(SwapPositionRepository swapPositionRepository, SwapTransaction swapTransaction){
        SwapPosition swapPosition = swapPositionRepository.getById(swapTransaction.getPositionId());
        swapPosition.setPositionStatus(failStatus);
        swapPositionRepository.save(swapPosition);
    }

    public void onFinish(SwapPositionRepository swapPositionRepository, SwapTransaction swapTransaction){
        SwapPosition swapPosition = swapPositionRepository.getById(swapTransaction.getPositionId());
        swapPosition.setPositionStatus(successStatus);
        swapPositionRepository.save(swapPosition);
    }
}
