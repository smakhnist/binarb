package com.aa.binarb.domain.transaction;

import com.aa.binarb.service.blockchain.bscscan.dto.TransactionCoreInfo;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;

import java.util.Date;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SwapTransaction {
    @Id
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

    @JsonIgnore
    private TransactionFinishedHandler transactionFinishedHandler;

    public SwapTransaction(double requestedAmountIn, Double minAmountOut, TransactionType transactionType, String instrumentName) {
        this.requestedAmountIn = requestedAmountIn;
        this.minAmountOut = minAmountOut;
        this.transactionType = transactionType;
        this.createdDate = new Date();
        this.instrumentName = instrumentName;
        this.status = TransactionStatus.CREATED;
    }
}
