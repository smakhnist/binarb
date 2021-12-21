package com.aa.binarb.service.transfer;

import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.transfer.dto.TransferResponse;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.DecimalUtil;
import com.aa.ira.common.IOUtils;
import com.aa.ira.common.properties.ResourceLoadUtil;
import com.aa.ira.common.template.TemplateUtils;
import com.aa.ira.notifier.TelegramSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Date;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;

import javax.annotation.PostConstruct;

import static org.apache.commons.lang3.ObjectUtils.defaultIfNull;

@Service
@RequiredArgsConstructor
@Slf4j
public class BlockchainTransferService {
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private ThreadPoolExecutor executorService;
    private final DEXService dexService;
    private final TelegramSender telegramSender;

    @Value("${transfer.service.endpoint}")
    private String SERVICE_ENDPOINT;

    @ReloadableValue("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @ReloadableValue("${binarb.transactions.gas.price}")
    private Integer GAS_PRICE;

    @ReloadableValue("${binarb.transactions.deadline.seconds}")
    private Integer DEADLINE_SECONDS;

    @Value("${binarb.exchange.thread.pool.size}")
    private int THREAD_POOL_SIZE;

    @Value("${binarb.telegram.receiver.channel}")
    private String TELEGRAM_CHANNEL;

    @PostConstruct
    private void postConstruct() {
        executorService = (ThreadPoolExecutor) Executors.newFixedThreadPool(THREAD_POOL_SIZE);
    }


    public SwapTransaction transfer(String positionId, String entryTokenId, String exitTokenId, String instrumentName, double amount, TransactionType transactionType, TransactionFinishedHandler transactionFinishedHandler) {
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

    private void perform(SwapTransaction transferTransaction, String entryTokenId, String exitTokenId) {
        executorService.execute(() -> {
            try {
                transferTransaction.setStatus(TransactionStatus.PENDING);
                swapTransactionRepository.save(transferTransaction);

                TransferResponse transferResponse = dexService.transfer(exitTokenId, entryTokenId, transferTransaction.getRequestedAmountIn(), GAS_LIMIT, GAS_PRICE);

                transferTransaction.setInitiateTransferResponse(transferResponse);

                if (0 == defaultIfNull(transferResponse.getError(), 0)) { // no error
                    transferTransaction.setTransactionHash(transferResponse.getTransactionHash());
                    transferTransaction.setSubmittedDate(new Date());
                    transferTransaction.setStatus(TransactionStatus.IN_PROGRESS);
                    sendTGTransactionInitiated(transferTransaction);
                } else {
                    String errorReason = transferResponse.getReason();
                    transferTransaction.setErrorReason(errorReason);
                    transferTransaction.setStatus(TransactionStatus.ERROR);
                    transferTransaction.getTransactionFinishedHandler().onFinish(swapPositionRepository, transferTransaction);
                    sendTG(String.format("Unable to initiate transfer transaction. Error reason: %s", errorReason));
                }
            } catch (Throwable throwable) {
                log.error("Error calling DEX transfer for {}, transactionId = '{}'", entryTokenId, transferTransaction.getId(), throwable);
                transferTransaction.setErrorReason(throwable.getMessage());
                transferTransaction.setStatus(TransactionStatus.INTERNAL_ERROR);
                transferTransaction.getTransactionFinishedHandler().onFinish(swapPositionRepository, transferTransaction);
            } finally {
                swapTransactionRepository.save(transferTransaction);
            }
        });
    }

    private void sendTGTransactionInitiated(SwapTransaction transaction) {
        try (InputStream templateIS = ResourceLoadUtil.load("/template/transaction_initiated.txt")) {
            sendTG(TemplateUtils.parseTemplate(IOUtils.toString(templateIS),
                    Map.of(
                            "transaction_type", transaction.getTransactionType().name(),
                            "instrument_name", transaction.getInstrumentName(),
                            "size", transaction.getRequestedAmountIn()
                    )
            ));
        } catch (Exception e) {
            log.error("sendTGSwapTransactionInitiated error:", e);
        }
    }

    private void sendTG(String message) {
        if (StringUtils.isNotEmpty(TELEGRAM_CHANNEL)) {
            telegramSender.sendMessageAsync(TELEGRAM_CHANNEL, message);
        } else {
            log.warn("Telegram channel for notifications isn't defined");
        }
    }
}
