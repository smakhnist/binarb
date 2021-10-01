package com.aa.binarb.domain;

import com.aa.binarb.service.bscscan.dto.TransactionCoreInfo;
import com.aa.binarb.service.pancake.dto.PancakeSwapResponse;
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

    private String transactionHash;

    private String positionId;

    private String instrumentName;

    private double requestedAmountIn;

    private Double minAmountOut;

    private Double actualAmountOut;

    private Double requestedPrice;

    private Double executionPrice;

    private Double bnbPrice;

    private boolean isEntry;

    private Date createdDate;
    private Date submittedDate;
    private Date finishDate;

    private TransactionStatusApiResponse transactionStatusApiResponse;

    private TransactionDetailsApiResponse transactionDetailsApiResponse;
    private TransactionReceiptApiResponse transactionReceiptApiResponse;
    private TransactionCoreInfo transactionCoreInfo;

    private PancakeSwapResponse initiateSwapResponse;

    private String errorReason;

    private TransactionStatus status;

    public SwapTransaction(String swapPositionId, double requestedAmountIn, Double minAmountOut, boolean isEntry, String instrumentName) {
        this.positionId = swapPositionId;
        this.requestedAmountIn = requestedAmountIn;
        this.minAmountOut = minAmountOut;
        this.isEntry = isEntry;
        this.createdDate = new Date();
        this.instrumentName = instrumentName;
        this.status = TransactionStatus.CREATED;
    }
}
