package com.aa.binarb.service.blockchain;

import java.io.InputStream;
import java.util.Date;
import java.util.List;
import java.util.Map;

import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.exception.ExternalApiException;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.blockchain.bscscan.BscscanCoreInfoBuilder;
import com.aa.binarb.service.blockchain.bscscan.BscscanService;
import com.aa.binarb.service.blockchain.bscscan.dto.BnbPricePriceResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.TransactionCoreInfo;
import com.aa.ira.common.IOUtils;
import com.aa.ira.common.properties.ResourceLoadUtil;
import com.aa.ira.common.template.TemplateUtils;
import com.aa.ira.notifier.TelegramSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class TransactionStatusManager {
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private final BscscanService bscscanService;
    private final BscscanCoreInfoBuilder bscscanCoreInfoBuilder;
    private final TelegramSender telegramSender;

    @Value("${binarb.telegram.receiver.channel}")
    private String TELEGRAM_CHANNEL;

    @Scheduled(fixedDelayString = "${binarb.transaction.status.manager.scheduled.fixed.delay}")
    private void updateTransactionStatus() {
        List<SwapTransaction> inProgressTransactions = swapTransactionRepository.findByStatus(TransactionStatus.IN_PROGRESS);
        for (SwapTransaction swapTransaction : inProgressTransactions) {
            String transactionHash = swapTransaction.getTransactionHash();
            try {
                    GetTransactionReceiptResponse transactionReceiptResponse = bscscanService.getTransactionReceipt(swapTransaction.getTransactionHash());

                    if (transactionReceiptResponse.getResult() != null) {
                        if ("0x1".equals(transactionReceiptResponse.getResult().getStatus())) {
                            try {
                                doOnTransactionFinish(swapTransaction, transactionReceiptResponse);
                                sendTGStatusSuccess(swapTransaction);
                            } catch (Exception e) {
                                logAndSendTGError(String.format("Error on extracting finished transaction details '%s'", transactionHash), e);
                            } finally {
                                setStatusAndSave(swapTransaction, TransactionStatus.FINISHED);
                            }
                        }else {
                            swapTransaction.setErrorReason("Transaction reverted"); // TODO: can implement getting full error
                            setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
                            sendTGStatusError(swapTransaction);
                        }
                    }
            } catch (Exception e){
                log.error("Error on processing transaction status. transaction_hash = '{}'", transactionHash, e);
                swapTransaction.setErrorReason(String.format("Error during get info from bscscan: %s", e.getMessage()));
                setStatusAndSave(swapTransaction, TransactionStatus.INTERNAL_ERROR);
            }
        }
    }

    private void setStatusAndSave(SwapTransaction swapTransaction, TransactionStatus status) {
        swapTransaction.setStatus(status);
        swapTransaction.setFinishDate(new Date());
        TransactionFinishedHandler transactionFinishedHandler = swapTransaction.getTransactionFinishedHandler();
        try {
            transactionFinishedHandler.onFinish(swapPositionRepository, swapTransaction);
        } catch (Exception e){
            log.error(e.getMessage(), e);
        }
        swapTransactionRepository.save(swapTransaction);
    }

    private void doOnTransactionFinish(SwapTransaction swapTransaction, GetTransactionReceiptResponse transactionReceiptResponse) {
        double bnbUsdPrice = getCurrentBnbUsdPrice();
        TransactionCoreInfo transactionCoreInfo = populateTransactionCoreInfo(swapTransaction, transactionReceiptResponse, bnbUsdPrice);

        double amountIn = transactionCoreInfo.getFromValue();
        double amountOut = transactionCoreInfo.getToValue();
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
            case BINANCE_DEPOSIT:
                return amountOut / amountIn;
            default:
                log.error("Unsupported transactionType {}", transactionType);
                return null;

        }
    }

    private TransactionCoreInfo populateTransactionCoreInfo(SwapTransaction swapTransaction, GetTransactionReceiptResponse transactionReceiptResponse, double ethUsdPrice) {
        GetTransactionByHashResponse transactionByHashResponse = bscscanService.getTransactionByHash(swapTransaction.getTransactionHash());
        swapTransaction.setTransactionDetailsApiResponse(transactionByHashResponse);
        swapTransaction.setTransactionReceiptApiResponse(transactionReceiptResponse);

        TransactionCoreInfo transactionCoreInfo = bscscanCoreInfoBuilder.build(transactionByHashResponse.getResult(), transactionReceiptResponse.getResult(), ethUsdPrice);
        swapTransaction.setTransactionCoreInfo(transactionCoreInfo);
        return transactionCoreInfo;
    }

    private double getCurrentBnbUsdPrice() {
        try {
            BnbPricePriceResponse bnbPriceResponse = bscscanService.getBnbPrice();
            if ("1".equals(bnbPriceResponse.getStatus())) {
                return Double.parseDouble(bnbPriceResponse.getResult().getEthusd());
            } else {
                throw new ExternalApiException(String.format("Unable to get current BNB/USD price. Bscscan response:\n%s", bnbPriceResponse));
            }
        } catch (ExternalApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ExternalApiException("Unable to get current BNB/USD price", e);
        }
    }

    private void sendTGStatusSuccess(SwapTransaction transaction) {
        try (InputStream templateIS = ResourceLoadUtil.load("/template/transaction_status_success.txt")) {
            telegramSender.sendMessageAsync(TELEGRAM_CHANNEL,
                    TemplateUtils.parseTemplate(IOUtils.toString(templateIS),
                            Map.of(
                                    "transaction_type", transaction.getTransactionType().name(),
                                    "instrument_name", transaction.getInstrumentName(),
                                    "tx_hash", transaction.getTransactionHash()
                                    // todo: actual size, execution_price and fees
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
                                    "instrument_name", transaction.getInstrumentName(),
                                    "tx_hash", transaction.getTransactionHash()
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
