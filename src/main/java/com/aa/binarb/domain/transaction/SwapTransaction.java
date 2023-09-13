package com.aa.binarb.domain.transaction;

import com.aa.binarb.domain.Exchange;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.blockchain.dto.DepositContractResponse;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.blockchain.dto.TransferResponse;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.ExchangeRequest;
import com.aa.ira.pure.execution.api.ExchangeResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;

import javax.validation.constraints.NotNull;
import java.util.Date;
import java.util.List;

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

    private Double minAmountOut;

    private Double actualAmountOut;

    private Double requestedPrice;

    private Double executionPrice;

    private Double bnbPrice;

    @NotNull
    private TransactionType transactionType;

    @NotNull
    private Date createdDate;
    private Date submittedDate;
    private Date finishDate;

    private TransactionReceiptResponse transactionReceiptResponse;
    private SwapCoreInfo swapCoreInfo;

    private SwapResponse initiateSwapResponse;
    private TransferResponse initiateTransferResponse; // for TransactionType.BINANCE_TRANSFER
    private DepositContractResponse initiateDepositContractResponse; // for TransactionType.DEPOSIT_CONTRACT

    // for BINANCE_CEX_EXECUTION
    private ExchangeRequest binanceExchangeRequest;
    private ExchangeResponse binanceExchangeResponse;

    // for BINANCE_WITHDRAW
    private WithdrawHistoryObject binanceWithdrawHistoryObject;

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
