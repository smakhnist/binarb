package com.aa.binarb.domain.transaction.handler;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.repository.SwapPositionRepository;

public class ChangeBinanceExchangeStatusTransactionHandler implements TransactionFinishedHandler {
    private static final long serialVersionUID = -7515350592390383711L;

    private final BinanceExchangeStatus successStatus;
    private final BinanceExchangeStatus failStatus;

    public ChangeBinanceExchangeStatusTransactionHandler(BinanceExchangeStatus successStatus, BinanceExchangeStatus failStatus) {
        this.successStatus = successStatus;
        this.failStatus = failStatus;
    }

    public void onFinish(SwapPositionRepository swapPositionRepository, SwapTransaction swapTransaction) {
        SwapPosition swapPosition = swapPositionRepository.getById(swapTransaction.getPositionId());
        BinanceExchangeStatus newBinanceExchangeStatus = swapTransaction.getStatus() == TransactionStatus.FINISHED ? successStatus : failStatus;
        swapPositionRepository.updateBinanceExchangeStatus(swapPosition.getId(), newBinanceExchangeStatus);
        swapPosition.setBinanceExchangeStatus(newBinanceExchangeStatus);
    }
}
