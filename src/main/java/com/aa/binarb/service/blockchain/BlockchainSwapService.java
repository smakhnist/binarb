package com.aa.binarb.service.blockchain;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.IDexOfferLevel;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.blockchain.domain.SwapMethod;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.swap.multidex.DexPathItem;
import com.aa.binarb.service.swap.multidex.MultiDexOfferLevel;
import com.aa.binarb.util.DecimalUtil;
import com.aa.binarb.util.StopWatch2;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.ira.common.IOUtils;
import com.aa.ira.common.ntp.NtpDateProvider;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;

@Service
@RequiredArgsConstructor
@Slf4j
public class BlockchainSwapService {

    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private ThreadPoolExecutor executorService;
    private final BlockchainDexService dexService;
    private final TelegramSender telegramSender;

    @Value("${binarb.exchange.thread.pool.size}")
    private int THREAD_POOL_SIZE;

    @Value("${binarb.telegram.receiver.channel}")
    private String TELEGRAM_CHANNEL;

    @PostConstruct
    private void postConstruct() {
        executorService = (ThreadPoolExecutor) Executors.newFixedThreadPool(THREAD_POOL_SIZE);
    }

    public SwapTransaction swap(String positionId, String entryTokenId, String exitTokenId, String instrumentName, DexInfo dexInfo, double amountIn,
                                Double minAmountOut, Double requestedPrice, IDexOfferLevel dexOfferLevel, int gasPrice, TransactionType transactionType,
                                SwapMethod swapMethod, TransactionFinishedHandler transactionFinishedHandler) {
        Objects.requireNonNull(positionId, "positionId may not be null"); // making sure Position has been persisted before sending transaction

        // we must to precise size value, otherwise we could have insufficient of funds to swap
        double amountInAdjusted = DecimalUtil.precise(amountIn, DecimalUtil.DEFAULT_PRECISE);

        SwapTransaction swapTransaction = new SwapTransaction(amountInAdjusted, minAmountOut, transactionType, instrumentName);
        swapTransaction.setPositionId(positionId);
        swapTransaction.setRequestedPrice(requestedPrice);
        swapTransaction.setTransactionFinishedHandler(transactionFinishedHandler);
        StopWatch2 stopWatch = new StopWatch2();
        swapTransactionRepository.save(swapTransaction);
        log.info("save created transaction {} millis", stopWatch.stop());

        perform(swapTransaction, entryTokenId, exitTokenId, dexInfo, dexOfferLevel, gasPrice, swapMethod);

        return swapTransaction;
    }

    private void perform(SwapTransaction swapTransaction, String entryTokenId, String exitTokenId, DexInfo dexInfo, IDexOfferLevel idexOfferLevel, int gasPrice, SwapMethod swapMethod) {
        executorService.execute(() -> {
            try {
                SwapResponse swapResponse;
                if (swapMethod == SwapMethod.SWAP_BY_CONTRACT){
                    if (idexOfferLevel instanceof DexOfferLevel) {
                        DexOfferLevel dexOfferLevel = (DexOfferLevel) idexOfferLevel;
                        List<String> path = swapTransaction.getTransactionType() == TransactionType.ENTRY ? dexOfferLevel.getAskPath() : dexOfferLevel.getBidPath();
                        swapResponse = dexService.swapSingleDex(entryTokenId, exitTokenId, swapTransaction.getRequestedAmountIn(), swapTransaction.getMinAmountOut(), dexInfo, path, gasPrice);
                    } else if (idexOfferLevel instanceof MultiDexOfferLevel) {
                        MultiDexOfferLevel multiDexOfferLevel = (MultiDexOfferLevel) idexOfferLevel;
                        List<DexPathItem> path = swapTransaction.getTransactionType() == TransactionType.ENTRY ? multiDexOfferLevel.getAskPath() : multiDexOfferLevel.getBidPath();
                        swapResponse = dexService.swapMultiDex(entryTokenId, exitTokenId, swapTransaction.getRequestedAmountIn(), swapTransaction.getMinAmountOut(), path, gasPrice);
                    } else {
                        throw new IllegalStateException(String.format("Undefined instance of idexOfferLevel '%s'", idexOfferLevel.getClass()));
                    }
                } else if (swapMethod == SwapMethod.SWAP_CYCLE_BY_CONTRACT){
                    swapResponse = dexService.swapCycleByContract();
                } else {
                    throw new IllegalStateException(String.format("Undefined SwapMethod '%s'", swapMethod));
                }

                swapTransaction.setInitiateSwapResponse(swapResponse);

                swapTransaction.setTransactionHash(swapResponse.getTransactionHash());
                swapTransaction.setExecutionPath(swapResponse.getPath());
                swapTransaction.setSubmittedDate(NtpDateProvider.getAsDate());
                swapTransaction.setStatus(TransactionStatus.IN_PROGRESS);
                sendTGTransactionInitiated(swapTransaction);

            } catch (Throwable throwable) {
                log.error("Error calling DEX swap for {}, transactionId = '{}'", entryTokenId, swapTransaction.getId(), throwable);
                swapTransaction.setErrorReason(throwable.getMessage());
                swapTransaction.setStatus(TransactionStatus.INTERNAL_ERROR);
                swapTransaction.getTransactionFinishedHandler().onFinish(swapPositionRepository, swapTransaction);
                sendTG(String.format("Unable to initiate swap transaction. Error reason: %s", throwable.getMessage()));
            } finally {
                swapTransactionRepository.save(swapTransaction);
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
