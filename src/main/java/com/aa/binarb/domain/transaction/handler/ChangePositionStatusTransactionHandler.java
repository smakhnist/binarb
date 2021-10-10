package com.aa.binarb.domain.transaction.handler;

import java.util.function.BiConsumer;

import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.repository.SwapPositionRepository;

public class ChangePositionStatusTransactionHandler implements TransactionFinishedHandler {
    private static final long serialVersionUID = -7515350592390383718L;

    private final PositionStatus successStatus;
    private final PositionStatus failStatus;
    private BiConsumer<SwapPosition, SwapTransaction> onSuccessExtraTask;

    public ChangePositionStatusTransactionHandler(PositionStatus successStatus, PositionStatus failStatus) {
        this.successStatus = successStatus;
        this.failStatus = failStatus;
    }

    public ChangePositionStatusTransactionHandler(PositionStatus successStatus, PositionStatus failStatus, BiConsumer<SwapPosition, SwapTransaction> onSuccessExtraTask) {
        this.successStatus = successStatus;
        this.failStatus = failStatus;
        this.onSuccessExtraTask = onSuccessExtraTask;
    }

    public void onFinish(SwapPositionRepository swapPositionRepository, SwapTransaction swapTransaction) {
        SwapPosition swapPosition = swapPositionRepository.getById(swapTransaction.getPositionId());
        swapPosition.setPositionStatus(swapTransaction.getStatus() == TransactionStatus.FINISHED ? successStatus : failStatus);
        swapPositionRepository.save(swapPosition);
    }
}
