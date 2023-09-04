package com.aa.binarb.domain.transaction.handler;

import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.repository.SwapPositionRepository;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ChangePositionStatusTransactionHandler implements TransactionFinishedHandler {
    private static final long serialVersionUID = -7515350592390383718L;

    private final PositionStatus successStatus;
    private final PositionStatus failStatus;

    public ChangePositionStatusTransactionHandler(PositionStatus successStatus, PositionStatus failStatus) {
        this.successStatus = successStatus;
        this.failStatus = failStatus;
    }

    public void onFinish(SwapPositionRepository swapPositionRepository, SwapTransaction swapTransaction) {
        SwapPosition swapPosition = swapPositionRepository.getById(swapTransaction.getPositionId());
        PositionStatus newPositionStatus = swapTransaction.getStatus() == TransactionStatus.FINISHED ? successStatus : failStatus;
        swapPositionRepository.updatePositionStatus(swapPosition.getId(), newPositionStatus);
        swapPosition.setPositionStatus(newPositionStatus);
    }
}
