package com.aa.binarb.controller.dto;

import java.util.Date;

import com.aa.binarb.domain.transaction.TransactionDetailsApiResponse;
import com.aa.binarb.domain.transaction.TransactionReceiptApiResponse;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionStatusApiResponse;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.service.blockchain.bscscan.dto.TransactionCoreInfo;
import com.aa.binarb.service.dex.dto.SwapResponse;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SwapTransactionDto {
    private String id;
    private String positionId;
    private String transactionHash;

    private String instrumentName;

    private double requestedAmountIn;

    private Double minAmountOut;

    private Double actualAmountOut;

    private Double requestedPrice;

    private Double executionPrice;

    private Double bnbPrice;

    private TransactionType transactionType;

    private Date createdDate;
    private Date submittedDate;
    private Date finishDate;

    private TransactionStatusApiResponse transactionStatusApiResponse;

    private TransactionDetailsApiResponse transactionDetailsApiResponse;
    private TransactionReceiptApiResponse transactionReceiptApiResponse;
    private TransactionCoreInfo transactionCoreInfo;

    private SwapResponse initiateSwapResponse;
    private String errorReason;
    private TransactionStatus status;
}
