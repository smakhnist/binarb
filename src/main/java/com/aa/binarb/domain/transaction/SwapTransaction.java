package com.aa.binarb.domain.transaction;

import java.util.Date;
import java.util.List;

import javax.validation.constraints.NotNull;

import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.ExchangeRequest;
import com.aa.ira.pure.execution.api.ExchangeResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.SwapCoreInfo;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TransferResponse;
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

    private List<String> executionPath;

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

    private TransactionDetailsApiResponse transactionDetailsApiResponse;
    private TransactionReceiptApiResponse transactionReceiptApiResponse;
    private SwapCoreInfo swapCoreInfo;

    private SwapResponse initiateSwapResponse;
    private TransferResponse initiateTransferResponse; // for TransactionType.TRANSFER

    // for BINANCE_CEX_EXECUTION
    private ExchangeRequest binanceExchangeRequest;
    private ExchangeResponse binanceExchangeResponse;

    private String errorReason;

    @NotNull
    private TransactionStatus status;

    private TransactionFinishedHandler transactionFinishedHandler;

    public SwapTransaction(double requestedAmountIn, Double minAmountOut, TransactionType transactionType, String instrumentName) {
        this.requestedAmountIn = requestedAmountIn;
        this.minAmountOut = minAmountOut;
        this.transactionType = transactionType;
        this.createdDate = NtpDateProvider.getAsDate();
        this.instrumentName = instrumentName;
        this.status = TransactionStatus.CREATED;
    }
}
