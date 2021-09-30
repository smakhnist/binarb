//package com.aa.binarb.service.swap;
//
//import java.io.InputStream;
//import java.util.Date;
//import java.util.List;
//
//import com.aa.binarb.domain.SwapTransaction;
//import com.aa.binarb.domain.TransactionStatus;
//import com.aa.binarb.repository.SwapTransactionRepository;
//import com.aa.ira.common.IOUtils;
//import com.aa.ira.common.properties.ResourceLoadUtil;
//import com.aa.ira.common.template.TemplateUtils;
//import com.aa.ira.notifier.TelegramSender;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.apache.commons.lang3.StringUtils;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.scheduling.annotation.Scheduled;
//import org.springframework.stereotype.Component;
//
//import static com.aa.binarb.util.CollectionUtil.mapOf;
//
//@Component
//@RequiredArgsConstructor
//@Slf4j
//public class TransactionStatusManager {
//    private final SwapTransactionRepository swapTransactionRepository;
//    private final EtherscanService etherscanService;
//    private final EtherscanCoreInfoBuilder etherscanCoreInfoBuilder;
//    private final TelegramSender telegramSender;
//
//    @Value("${binarb.telegram.receiver.channel}")
//    private String TELEGRAM_CHANNEL;
//
//    @Scheduled(fixedDelayString = "${plutus.transaction.status.manager.scheduled.fixed.delay}")
//    private void updateTransactionStatus() {
//        List<SwapTransaction> inProgressTransactions = swapTransactionRepository.findByStatus(TransactionStatus.IN_PROGRESS);
//        for (SwapTransaction swapTransaction : inProgressTransactions) {
//            String transactionHash = swapTransaction.getTransactionHash();
//            GetStatusResponse statusResponse = null;
//            try {
//                statusResponse = etherscanService.getTransactionStatus(transactionHash);
//                if ("0".equals(statusResponse.getResult().getIsError())) { // not error
//
//                    GetTransactionReceiptResponse transactionReceiptResponse = etherscanService.getTransactionReceipt(swapTransaction.getTransactionHash());
//
//                    if (transactionReceiptResponse.getResult() != null && "0x1".equals(transactionReceiptResponse.getResult().getStatus())) {
//                        try {
//                            doOnTransactionFinish(swapTransaction, transactionReceiptResponse);
//                            sendTGStatusSuccess(swapTransaction);
//                        }
//                        catch(Exception e) {
//                            logAndSendTGError(String.format("Error on extracting finished transaction details '%s'", transactionHash), e);
//                        } finally {
//                            setStatusAndSave(swapTransaction, statusResponse, TransactionStatus.FINISHED);
//                        }
//                    }
//                } else {
//                    String errorReason = StringUtils.isNotEmpty(statusResponse.getResult().getErrDescription()) ? statusResponse.getResult().getErrDescription() : statusResponse.getMessage();
//                    swapTransaction.setErrorReason(errorReason); // yes statusResponse.getMessage() contains useful info
//                    setStatusAndSave(swapTransaction, statusResponse, TransactionStatus.ERROR);
//                    sendTGStatusError(swapTransaction);
//                }
//            } catch (Exception e){
//                log.error("Error on processing transaction status. transaction_hash = '{}'", transactionHash, e);
//                setStatusAndSave(swapTransaction, statusResponse, TransactionStatus.INTERNAL_ERROR);
//            }
//        }
//    }
//
//    private void setStatusAndSave(SwapTransaction swapTransaction, GetStatusResponse getStatusResponse, TransactionStatus status) {
//        swapTransaction.setTransactionStatusApiResponse(getStatusResponse);
//        swapTransaction.setStatus(status);
//        swapTransaction.setFinishDate(new Date());
//        swapTransactionRepository.save(swapTransaction);
//    }
//
//    private void doOnTransactionFinish(SwapTransaction swapTransaction, GetTransactionReceiptResponse transactionReceiptResponse) {
//        double ethUsdPrice = getCurrentEthUsdPrice();
//        TransactionCoreInfo transactionCoreInfo = populateTransactionCoreInfo(swapTransaction, transactionReceiptResponse, ethUsdPrice);
//
//        double ethValue = swapTransaction.isEntry() ? transactionCoreInfo.getFromValue() : transactionCoreInfo.getToValue();
//        double coinsValue = swapTransaction.isEntry() ? transactionCoreInfo.getToValue() : transactionCoreInfo.getFromValue();
//
//        double executionPrice = ethValue / coinsValue;
//
//        swapTransaction.setActualAmountETH(ethValue);
//        swapTransaction.setActualAmountCoin(coinsValue);
//        swapTransaction.setExecutionPrice(executionPrice);
//        swapTransaction.setEthPrice(ethUsdPrice);
//    }
//
//    private TransactionCoreInfo populateTransactionCoreInfo(SwapTransaction swapTransaction, GetTransactionReceiptResponse transactionReceiptResponse, double ethUsdPrice) {
//        GetTransactionByHashResponse transactionByHashResponse = etherscanService.getTransactionByHash(swapTransaction.getTransactionHash());
//        swapTransaction.setTransactionDetailsApiResponse(transactionByHashResponse);
//        swapTransaction.setTransactionReceiptApiResponse(transactionReceiptResponse);
//
//        TransactionCoreInfo transactionCoreInfo = etherscanCoreInfoBuilder.build(transactionByHashResponse.getResult(), transactionReceiptResponse.getResult(), ethUsdPrice);
//        swapTransaction.setTransactionCoreInfo(transactionCoreInfo);
//        return transactionCoreInfo;
//    }
//
//    private double getCurrentEthUsdPrice() {
//        try {
//            EthPricePriceResponse ethPriceResponse = etherscanService.getEthPrice();
//            if ("1".equals(ethPriceResponse.getStatus())) {
//                return Double.parseDouble(ethPriceResponse.getResult().getEthusd());
//            } else {
//                throw new ExternalApiException(String.format("Unable to get current ETH/USD price. Etherscan response:\n%s", ethPriceResponse));
//            }
//        } catch (ExternalApiException e) {
//            throw e;
//        } catch (Exception e) {
//            throw new ExternalApiException("Unable to get current ETH/USD price", e);
//        }
//    }
//
//    private void sendTGStatusSuccess(SwapTransaction transaction) {
//        try (InputStream templateIS = ResourceLoadUtil.load("/template/transaction_status_success.txt")) {
//            telegramSender.sendMessageAsync(TELEGRAM_CHANNEL,
//                    TemplateUtils.parseTemplate(IOUtils.toString(templateIS),
//                            mapOf(
//                                    "entry_or_exit", transaction.isEntry() ? "Entry" : "Exit",
//                                    "pair_name", transaction.getSwapPair().getPair(),
//                                    "tx_hash", transaction.getTransactionHash()
//                                    // todo: actual size, execution_price and fees
//                            )
//                    ));
//        } catch (Exception e) {
//            log.error("sendTGStatusSuccess error:", e);
//        }
//    }
//
//    private void sendTGStatusError(SwapTransaction transaction) {
//        try (InputStream templateIS = ResourceLoadUtil.load("/template/transaction_status_failed.txt")) {
//            telegramSender.sendMessageAsync(TELEGRAM_CHANNEL,
//                    TemplateUtils.parseTemplate(IOUtils.toString(templateIS),
//                            mapOf(
//                                    "entry_or_exit", transaction.isEntry() ? "Entry" : "Exit",
//                                    "pair_name", transaction.getSwapPair().getPair(),
//                                    "tx_hash", transaction.getTransactionHash()
//                            )
//                    ));
//        } catch (Exception e) {
//            log.error("sendTGStatusError error:", e);
//        }
//    }
//
//    private void logAndSendTGError(String message, Exception e) {
//        log.error(message, e);
//        telegramSender.sendMessageAsync(TELEGRAM_CHANNEL, message + ". Error: " + e.getMessage());
//    }
//}
