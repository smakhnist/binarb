package com.aa.binarb.domain;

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

    private double requestedAmount;

    private Double minAmountOut;

    private String instrumentName;

    private Double actualAmountOut;

    private boolean isEntry;

    private double recievedCoins;

    private Date createdDate;
    private Date submittedDate;
    private Date finishDate;

    private PancakeSwapResponse initiateSwapResponse;

    private String errorReason;

    private TransactionStatus status;

    public SwapTransaction(String swapPositionId, double requestedAmount, Double minAmountOut, boolean isEntry, String instrumentName) {
        this.positionId = swapPositionId;
        this.requestedAmount = requestedAmount;
        this.minAmountOut = minAmountOut;
        this.isEntry = isEntry;
        this.createdDate = new Date();
        this.instrumentName = instrumentName;
        this.status = TransactionStatus.CREATED;
    }
}
