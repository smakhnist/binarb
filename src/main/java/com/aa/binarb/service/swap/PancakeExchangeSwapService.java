package com.aa.binarb.service.swap;

import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.domain.TransactionStatus;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.service.pancake.dto.PancakeSwapResponse;
import com.aa.binarb.spring.ReloadableValue;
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
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;

import static com.aa.binarb.util.CollectionUtil.mapOf;
import static org.apache.commons.lang3.ObjectUtils.defaultIfNull;

@Service
@RequiredArgsConstructor
@Slf4j
public class PancakeExchangeSwapService{

    private final SwapTransactionRepository swapTransactionRepository;
    private ThreadPoolExecutor executorService;
    private final PancakeService pancakeService;
    private final TelegramSender telegramSender;

    @Value("${binarb.exchange.thread.pool.size}")
    private int THREAD_POOL_SIZE;

    @Value("${binarb.telegram.receiver.channel}")
    private String TELEGRAM_CHANNEL;

    @ReloadableValue("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @ReloadableValue("${binarb.transactions.gas.price}")
    private Double GAS_PRICE;

    @ReloadableValue("${binarb.transactions.deadline.seconds}")
    private Integer DEADLINE_SECONDS;

    @ReloadableValue("${binarb.transactions.slippage.percent}")
    private Double SLIPPAGE_PERCENT;

    @PostConstruct
    private void postConstruct() {
        executorService = (ThreadPoolExecutor) Executors.newFixedThreadPool(THREAD_POOL_SIZE);
    }

    public SwapTransaction swap(String entryTokenId, String exitTokenId, String instrumentName, double amountIn, Double minAmountOut, Double requestedPrice, boolean isEntry, String entryTransactionId) {
        // we must to precise size value, otherwise we could have insufficient of funds to swap
        double amountInAdjusted = DecimalUtil.precise(amountIn, DecimalUtil.DEFAULT_PRECISE);

        SwapTransaction swapTransaction = new SwapTransaction(amountInAdjusted, minAmountOut, isEntry, instrumentName);
        swapTransaction.setEntry(isEntry);
        swapTransaction.setEntryTransactionId(entryTransactionId);
        swapTransaction.setRequestedPrice(requestedPrice);
        swapTransactionRepository.save(swapTransaction);

        perform(swapTransaction, entryTokenId, exitTokenId);

        return swapTransaction;

    }

    private void perform(SwapTransaction swapTransaction, String entryTokenId, String exitTokenId) {
        executorService.execute(() -> {
            try {
                swapTransaction.setStatus(TransactionStatus.PENDING);
                swapTransactionRepository.save(swapTransaction);

                String tokenFrom = swapTransaction.isEntry() ? entryTokenId : exitTokenId;
                String tokenTo = swapTransaction.isEntry() ? exitTokenId : entryTokenId;

                PancakeSwapResponse pancakeSwapResponse = pancakeService.swap(tokenFrom, tokenTo, swapTransaction.getRequestedAmountIn(), swapTransaction.getMinAmountOut(), DEADLINE_SECONDS, SLIPPAGE_PERCENT, GAS_LIMIT, GAS_PRICE);

                swapTransaction.setInitiateSwapResponse(pancakeSwapResponse);

                if (0 == defaultIfNull(pancakeSwapResponse.getError(), 0)) { // no error
                    swapTransaction.setTransactionHash(pancakeSwapResponse.getTransactionHash());
                    swapTransaction.setSubmittedDate(new Date());
                    swapTransaction.setStatus(TransactionStatus.IN_PROGRESS);
                    sendTGSwapTransactionInitiated(swapTransaction);
                } else {
                    String errorReason = pancakeSwapResponse.getReason();
                    swapTransaction.setErrorReason(errorReason);
                    swapTransaction.setStatus(TransactionStatus.ERROR);
                    sendTG(String.format("Unable to initiate uniswap transaction. Error reason: %s", errorReason));
                }
            } catch (Throwable throwable) {
                log.error("Error calling pancake exchange for {}, transactionId = '{}'", entryTokenId, swapTransaction.getId());
                swapTransaction.setErrorReason(throwable.getMessage());
                swapTransaction.setStatus(TransactionStatus.INTERNAL_ERROR);
            } finally {
                swapTransactionRepository.save(swapTransaction);
            }
        });
    }

    private void sendTGSwapTransactionInitiated(SwapTransaction transaction) {
        try (InputStream templateIS = ResourceLoadUtil.load("/template/position_transaction_initiated.txt")) {
            sendTG(TemplateUtils.parseTemplate(IOUtils.toString(templateIS),
                    mapOf(
                            "entry_or_exit", transaction.isEntry() ? "Entry" : "Exit",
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
