package com.aa.binarb.service.blockchain;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionReceiptResponse;
import com.aa.binarb.domain.transaction.TransactionReceiptStatus;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.PriceRecorder;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import com.aa.binarb.service.blockchain.transaction.BlockchainTransactionInfoService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.util.CachedSupplier;
import com.aa.ira.common.IOUtils;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.common.properties.ResourceLoadUtil;
import com.aa.ira.common.template.TemplateUtils;
import com.aa.ira.notifier.TelegramSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class TransactionStatusManager {
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private final BlockchainTransactionInfoService blockchainTransactionInfoService;
    private final TelegramSender telegramSender;
    private final PriceRecorder priceRecorder;
    private final AuditService auditService;
    private final DatabankService databankService;
    private final InstrumentService instrumentService;

    @Value("${binarb.telegram.receiver.channel}")
    private String TELEGRAM_CHANNEL;

    // calling API to get bnbPrice not frequent than 1 min (in order to mitigate BscScan rate limit)
    private final CachedSupplier<Double> bnbPriceCachedSupplier = new CachedSupplier<>(this::getCurrentChainCoinUsdPrice, 60000);

    @Scheduled(fixedDelayString = "${binarb.transaction.status.manager.scheduled.fixed.delay}")
    private void updateTransactionStatus() {
        List<SwapTransaction> inProgressTransactions = swapTransactionRepository.findByStatus(TransactionStatus.IN_PROGRESS);
        // filter out BINANCE_CEX_EXECUTION and BINANCE_CEX_EXECUTION
        inProgressTransactions = inProgressTransactions.stream().filter(t -> !TransactionType.NOT_BLOCKCHAIN_TRANSACTION_TYPES.contains(t.getTransactionType())).collect(Collectors.toList());

        for (SwapTransaction swapTransaction : inProgressTransactions) {
            String transactionHash = swapTransaction.getTransactionHash();
            try {
                TransactionReceiptResponse transactionReceiptResponse = blockchainTransactionInfoService.getTransactionReceiptResponse(transactionHash);
                if (transactionReceiptResponse.getStatus() == TransactionReceiptStatus.FINISHED) {
                    try {
                        doOnTransactionFinish(swapTransaction, transactionReceiptResponse);
                        sendTGStatusSuccess(swapTransaction);
                        setStatusAndSave(swapTransaction, TransactionStatus.FINISHED);
                    } catch (Exception e) {
                        logAndSendTGError(String.format("Error on extracting finished transaction details '%s'", transactionHash), e);
                        setStatusAndSave(swapTransaction, TransactionStatus.INTERNAL_ERROR);
                    }
                } else if (transactionReceiptResponse.getStatus() == TransactionReceiptStatus.ERROR) {
                    swapTransaction.setErrorReason("Transaction reverted"); // TODO: can implement getting full error
                    setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
                    sendTGStatusError(swapTransaction);

                    SwapPosition swapPosition = swapPositionRepository.getById(swapTransaction.getPositionId());
                    Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());
                    PriceRecord priceRecord = priceRecorder.getLatest(instrument.getKey());

                    auditService.audit(AuditType.SWAP_ERROR,
                            String.format("Transaction error. Entry ask price: %.8f, ask price on error:%.8f",
                                    swapPosition.getEntryPriceRecord().getPrimaryDexAsk(),
                                    priceRecord.getPrimaryDexAsk()),
                            instrument.getKey().toString());

                }
            } catch (Exception e) {
                log.error("Error on processing transaction status. transaction_hash = '{}'", transactionHash, e);
                swapTransaction.setErrorReason(String.format("Error during get transaction info: %s", e.getMessage()));
                setStatusAndSave(swapTransaction, TransactionStatus.INTERNAL_ERROR);
            }
        }
    }

    private void setStatusAndSave(SwapTransaction swapTransaction, TransactionStatus status) {
        swapTransaction.setStatus(status);
        swapTransaction.setFinishDate(NtpDateProvider.getAsDate());
        swapTransactionRepository.save(swapTransaction);
        TransactionFinishedHandler transactionFinishedHandler = swapTransaction.getTransactionFinishedHandler();
        try {
            transactionFinishedHandler.onFinish(swapPositionRepository, swapTransaction);
        } catch (Exception e){
            log.error(e.getMessage(), e);
        }
        swapTransactionRepository.save(swapTransaction);
    }

    private void doOnTransactionFinish(SwapTransaction swapTransaction, TransactionReceiptResponse transactionReceiptResponse) {
        double bnbUsdPrice = bnbPriceCachedSupplier.get();
        SwapCoreInfo swapCoreInfo = populateTransactionCoreInfo(swapTransaction, transactionReceiptResponse, bnbUsdPrice);

        double amountIn = swapCoreInfo.getFromValue();
        double amountOut = swapCoreInfo.getToValue();
        Double executionPrice = getExecutionPrice(swapTransaction, amountIn, amountOut);

        swapTransaction.setActualAmountOut(amountOut);
        swapTransaction.setExecutionPrice(executionPrice);
        swapTransaction.setBnbPrice(bnbUsdPrice);
    }

    private Double getExecutionPrice(SwapTransaction swapTransaction, double amountIn, double amountOut) {
        TransactionType transactionType = swapTransaction.getTransactionType();
        switch (transactionType) {
            case ENTRY:
                return amountIn / amountOut;
            case EXIT:
                return amountOut / amountIn;
            case BINANCE_TRANSFER:
            case BINANCE_WITHDRAW:
                return null;
            default:
                log.error("Unexpected transactionType {}", transactionType);
                return null;
        }
    }

    private SwapCoreInfo populateTransactionCoreInfo(SwapTransaction swapTransaction, TransactionReceiptResponse transactionReceiptResponse, double chainCoinUsdPrice) {
        SwapCoreInfo swapCoreInfo= blockchainTransactionInfoService.buildSwapCoreInfo(swapTransaction.getTransactionHash(), transactionReceiptResponse, chainCoinUsdPrice);
        swapTransaction.setSwapCoreInfo(swapCoreInfo);
        swapTransaction.setTransactionReceiptResponse(transactionReceiptResponse);
        return swapCoreInfo;
    }

    private double getCurrentChainCoinUsdPrice() {
        // TODO: Get the price of the main coin depending on the chain
        Double price = QuoteCurrencyHelper.getQuoteCurrencyPrice(databankService, "BNB");
        if (price == null) {
            throw new RuntimeException("Unable to get current BNB/USD price");
        }
        return price;
    }

    private void sendTGStatusSuccess(SwapTransaction transaction) {
        try (InputStream templateIS = ResourceLoadUtil.load("/template/transaction_status_success.txt")) {
            telegramSender.sendMessageAsync(TELEGRAM_CHANNEL,
                    TemplateUtils.parseTemplate(IOUtils.toString(templateIS),
                            Map.of(
                                    "transaction_type", transaction.getTransactionType().name(),
                                    "instrument_name", transaction.getInstrumentName()
                            )
                    ));
        } catch (Exception e) {
            log.error("sendTGStatusSuccess error:", e);
        }
    }

    private void sendTGStatusError(SwapTransaction transaction) {
        try (InputStream templateIS = ResourceLoadUtil.load("/template/transaction_status_failed.txt")) {
            telegramSender.sendMessageAsync(TELEGRAM_CHANNEL,
                    TemplateUtils.parseTemplate(IOUtils.toString(templateIS),
                            Map.of(
                                    "transaction_type", transaction.getTransactionType().name(),
                                    "instrument_name", transaction.getInstrumentName()
                            )
                    ));
        } catch (Exception e) {
            log.error("sendTGStatusError error:", e);
        }
    }

    private void logAndSendTGError(String message, Exception e) {
        log.error(message, e);
        telegramSender.sendMessageAsync(TELEGRAM_CHANNEL, message + ". Error: " + e.getMessage());
    }
}
