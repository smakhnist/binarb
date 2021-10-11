package com.aa.binarb.service.blockchain;

import java.io.InputStream;
import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import javax.annotation.PostConstruct;

import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.dto.SwapResponse;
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

import javax.annotation.PostConstruct;
import java.io.InputStream;
import java.util.Date;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;

import static com.aa.binarb.util.CollectionUtil.mapOf;
import static org.apache.commons.lang3.ObjectUtils.defaultIfNull;

@Service
@RequiredArgsConstructor
@Slf4j
public class CoinSwapService {

    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private ThreadPoolExecutor executorService;
    private final DEXService dexService;
    private final TelegramSender telegramSender;

    @Value("${binarb.exchange.thread.pool.size}")
    private int THREAD_POOL_SIZE;

    @Value("${binarb.telegram.receiver.channel}")
    private String TELEGRAM_CHANNEL;

    @ReloadableValue("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @ReloadableValue("${binarb.transactions.gas.price}")
    private Integer GAS_PRICE;

    @ReloadableValue("${binarb.transactions.deadline.seconds}")
    private Integer DEADLINE_SECONDS;

    @PostConstruct
    private void postConstruct() {
        executorService = (ThreadPoolExecutor) Executors.newFixedThreadPool(THREAD_POOL_SIZE);
    }

    public SwapTransaction swap(String positionId, String entryTokenId, String exitTokenId, String instrumentName, double amountIn, Double minAmountOut, Double requestedPrice, TransactionType transactionType, TransactionFinishedHandler transactionFinishedHandler) {
        Objects.requireNonNull(positionId, "positionId may not be null"); // making sure Position has been persisted before sending transaction

        // we must to precise size value, otherwise we could have insufficient of funds to swap
        double amountInAdjusted = DecimalUtil.precise(amountIn, DecimalUtil.DEFAULT_PRECISE);

        SwapTransaction swapTransaction = new SwapTransaction(amountInAdjusted, minAmountOut, transactionType, instrumentName);
        swapTransaction.setTransactionType(transactionType);
        swapTransaction.setPositionId(positionId);
        swapTransaction.setRequestedPrice(requestedPrice);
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

    private void sendTGSwapTransactionInitiated(SwapTransaction transaction) {
        try (InputStream templateIS = ResourceLoadUtil.load("/template/position_transaction_initiated.txt")) {
            sendTG(TemplateUtils.parseTemplate(IOUtils.toString(templateIS),
                    mapOf(
                            "transaction_type", transaction.getTransactionType().name(),
                            "instrument_name", transaction.getInstrumentName(),
                            "size", transaction.getRequestedAmountIn(),
                            "tx_hash", transaction.getTransactionHash()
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
