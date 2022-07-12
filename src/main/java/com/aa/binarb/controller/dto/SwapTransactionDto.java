package com.aa.binarb.controller.dto;

import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;
import java.util.List;

@Getter
@Setter // setters are used with reflections
public class SwapTransactionDto {
    private String id;
    private String positionId;
    private String transactionHash;
    private List<String> executionPath;

    private String instrumentName;

    private double requestedAmountIn;

    private Double minAmountOut;

    private Double actualAmountOut;

    private Double requestedPrice;

    private Double executionPrice;

    private Double bnbPrice;

    private TransactionType transactionType;

    private WithdrawHistoryObject binanceWithdrawHistoryObject;

    private Date createdDate;
    private Date submittedDate;
    private Date finishDate;

    private SwapCoreInfo swapCoreInfo;

    // we specifically dont want api response objects in Dto (they are stored in db and it's enough)
    // private TransactionDetailsApiResponse transactionDetailsApiResponse;
    // private TransactionReceiptApiResponse transactionReceiptApiResponse;
    // private SwapResponse initiateSwapResponse;

    private String errorReason;
    private TransactionStatus status;
}
