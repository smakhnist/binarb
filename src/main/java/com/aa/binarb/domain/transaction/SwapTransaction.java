package com.aa.binarb.domain.transaction;

import java.util.Date;

import javax.validation.constraints.NotNull;

import com.aa.binarb.service.blockchain.bscscan.dto.TransactionCoreInfo;
import com.aa.binarb.service.dex.dto.SwapResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SwapTransaction {
    @Id
    private String id;
    @NotNull
    private String positionId;

    private String transactionHash;

    @NotNull
    private String instrumentName;

    @NotNull
    private double requestedAmountIn;

    @NotNull
    private Double minAmountOut;

    private Double actualAmountOut;

    @NotNull
    private Double requestedPrice;

    private Double executionPrice;

    private Double bnbPrice;

    @NotNull
    private TransactionType transactionType;

    @NotNull
    private Date createdDate;
    private Date submittedDate;
    private Date finishDate;

    private TransactionStatusApiResponse transactionStatusApiResponse;

    private TransactionDetailsApiResponse transactionDetailsApiResponse;
    private TransactionReceiptApiResponse transactionReceiptApiResponse;
    private TransactionCoreInfo transactionCoreInfo;

    private SwapResponse initiateSwapResponse;

    private String errorReason;

    @NotNull
    private TransactionStatus status;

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
