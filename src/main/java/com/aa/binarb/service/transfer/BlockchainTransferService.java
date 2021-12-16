package com.aa.binarb.service.transfer;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.transfer.dto.TransferResponse;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.DecimalUtil;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import static org.apache.commons.lang3.ObjectUtils.defaultIfNull;

@Service
@RequiredArgsConstructor
public class BlockchainTransferService {
    private final RestCallerService restCallerService;
    private final DEXService dexService;
    private final SwapTransactionRepository swapTransactionRepository;

    @Value("${transfer.service.endpoint}")
    private String SERVICE_ENDPOINT;

    @ReloadableValue("${binarb.transactions.gas.limit}")
    private String GAS_LIMIT;

    @ReloadableValue("${binarb.transactions.gas.price}")
    private String GAS_PRICE;

    public SwapTransaction swap(String positionId, String entryTokenId, String exitTokenId, String instrumentName, double amount, TransactionType transactionType, TransactionFinishedHandler transactionFinishedHandler) {
        Objects.requireNonNull(positionId, "positionId may not be null"); // making sure Position has been persisted before sending transaction

        // we must to precise size value, otherwise we could have insufficient of funds to swap
        double amountAdjusted = DecimalUtil.precise(amount, DecimalUtil.DEFAULT_PRECISE);

        SwapTransaction swapTransaction = new SwapTransaction(amountAdjusted, amountAdjusted, transactionType, instrumentName);
        swapTransaction.setPositionId(positionId);
        swapTransaction.setRequestedPrice(null);
        swapTransaction.setTransactionFinishedHandler(transactionFinishedHandler);
        swapTransactionRepository.save(swapTransaction);

        perform(swapTransaction, entryTokenId, exitTokenId);

        return swapTransaction;
    }

    private void perform(SwapTransaction swapTransaction, String entryTokenId, String exitTokenId) {
        executorService.execute(() -> {
            try {
                swapTransaction.setStatus(TransactionStatus.PENDING);
                swapTransactionRepository.save(swapTransaction);

                SwapResponse swapResponse = dexService
                        .swap(entryTokenId, exitTokenId, swapTransaction.getRequestedAmountIn(), swapTransaction.getMinAmountOut(), DEADLINE_SECONDS, GAS_LIMIT, GAS_PRICE);

                swapTransaction.setInitiateSwapResponse(swapResponse);

                if (0 == defaultIfNull(swapResponse.getError(), 0)) { // no error
                    swapTransaction.setTransactionHash(swapResponse.getTransactionHash());
                    swapTransaction.setSubmittedDate(new Date());
                    swapTransaction.setStatus(TransactionStatus.IN_PROGRESS);
                    sendTGSwapTransactionInitiated(swapTransaction);
                } else {
                    String errorReason = swapResponse.getReason();
                    swapTransaction.setErrorReason(errorReason);
                    swapTransaction.setStatus(TransactionStatus.ERROR);
                    swapTransaction.getTransactionFinishedHandler().onFinish(swapPositionRepository, swapTransaction);
                    sendTG(String.format("Unable to initiate swap transaction. Error reason: %s", errorReason));
                }
            } catch (Throwable throwable) {
                log.error("Error calling DEX swap for {}, transactionId = '{}'", entryTokenId, swapTransaction.getId());
                swapTransaction.setErrorReason(throwable.getMessage());
                swapTransaction.setStatus(TransactionStatus.INTERNAL_ERROR);
                swapTransaction.getTransactionFinishedHandler().onFinish(swapPositionRepository, swapTransaction);
            } finally {
                swapTransactionRepository.save(swapTransaction);
            }
        });
    }

}
