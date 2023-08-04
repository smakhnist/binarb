package com.aa.binarb.service.binance;

import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.exception.ObjectNotFoundException;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.AccountInformationObject;
import com.aa.binarb.service.binance.dto.BinanceBalanceObject;
import com.aa.binarb.service.binance.dto.NetworkInformationObject;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.util.DecimalUtil;
import com.aa.binarb.util.ThreadUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.web3j.crypto.Credentials;

import javax.annotation.PostConstruct;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BinanceWithdrawalService {

    private static final int WITHDRAW_STATUS_UPDATE_DELAY_SECONDS = 5;
    private static final int ACCOUNT_INFO_UPDATE_DELAY_SECONDS = 1;
    private static final int WAIT_AFTER_BALANCE_CONFIRM_SECONDS = 3;
    private static final int ACCOUNT_INFO_UPDATE_MAX_ATTEMPTS = 10;

    private final BinanceDirectApiService binanceDirectApiService;
    private final BinanceInstrumentsInfoService binanceInstrumentsInfoService;
    private final SwapTransactionRepository swapTransactionRepository;

    private final Map<String, SwapTransaction> withdrawTransactionsMap = new HashMap<>();
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();

    @Value("${blockchain.contract.address}")
    private String CONTRACT_ADDRESS;
    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    private String walletAddress;

    @PostConstruct
    private void postContstruct() {
        Credentials credentials = Credentials.create(WALLET_PRIVATE_KEY);
        walletAddress = credentials.getAddress();

        scheduledExecutorService.scheduleAtFixedRate(() -> {
            for (Iterator<Map.Entry<String, SwapTransaction>> iterator = withdrawTransactionsMap.entrySet().iterator(); iterator.hasNext(); ) {
                Map.Entry<String, SwapTransaction> entry = iterator.next();
                String withdrawOrderId = entry.getKey();
                SwapTransaction swapTransaction = entry.getValue();

                try {
                    WithdrawHistoryObject withdrawHistoryObject = binanceDirectApiService.getWithdrawUpdate(withdrawOrderId);
                    WithdrawStatus withdrawStatus = WithdrawStatus.fromCode(withdrawHistoryObject.getStatus());
                    if (WithdrawStatus.TRANSACTION_SENDED_STATUS_SET.contains(withdrawStatus) && withdrawHistoryObject.getTxId() != null) {
                        swapTransaction.setTransactionHash(withdrawHistoryObject.getTxId());
                        swapTransaction.setStatus(TransactionStatus.IN_PROGRESS);

                        iterator.remove();
                        swapTransaction.setBinanceWithdrawHistoryObject(withdrawHistoryObject);
                        swapTransactionRepository.save(swapTransaction);
                    } else if (WithdrawStatus.ERROR_STATUS_SET.contains(withdrawStatus)) {
                        swapTransaction.setStatus(TransactionStatus.ERROR);
                        swapTransaction.setErrorReason(String.format("Withdraw failed. status from binance: %s", withdrawStatus));

                        iterator.remove();
                        swapTransaction.setBinanceWithdrawHistoryObject(withdrawHistoryObject);
                        swapTransactionRepository.save(swapTransaction);
                    }
                } catch (ObjectNotFoundException e) {
                    // nothing. It's ok
                } catch (Exception e) {
                    log.error("Unable to execute scheduled task for withdrawOrderId '{}'", withdrawOrderId, e);
                }
            }
        }, 0, WITHDRAW_STATUS_UPDATE_DELAY_SECONDS, TimeUnit.SECONDS);
    }

    public void wrapBnb() {

    }

    public SwapTransaction withdraw(SwapPosition swapPosition, String withdrawOrderId, String coin, double amount, TransactionFinishedHandler transactionFinishedHandler) {
        NetworkInformationObject coinNetworkInformationObject  = binanceInstrumentsInfoService.getCoinInfo(coin);
        double adjustedAmount = DecimalUtil.floor(amount, coinNetworkInformationObject.getWithdrawIntegerMultiple());

        String withdrawWallet;
        TransactionType transactionType;
        if (coin.equalsIgnoreCase("BNB")) {
            // we must deposit BNB to contract through contract function by calling it from the wallet
            withdrawWallet = walletAddress;
            transactionType = TransactionType.BINANCE_BNB_WITHDRAW;
        } else {
            transactionType = TransactionType.BINANCE_WITHDRAW;
            withdrawWallet = CONTRACT_ADDRESS;
        }
        waitForBalance(adjustedAmount, coin);
        binanceDirectApiService.requestWithdraw(withdrawOrderId, coin, withdrawWallet, adjustedAmount);
        SwapTransaction swapTransaction = new SwapTransaction(amount,amount, transactionType,
                swapPosition.getInstrument());
        swapTransaction.setTransactionFinishedHandler(transactionFinishedHandler);
        swapTransaction.setPositionId(swapPosition.getId());

        SwapTransaction prevTransaction = withdrawTransactionsMap.putIfAbsent(withdrawOrderId, swapTransaction);
        if (prevTransaction != null) {
            throw new IllegalStateException(String.format("withdrawal order '%s' isn't unique", withdrawOrderId));
        }
        return swapTransaction;
    }

    private void waitForBalance(double needBalance, String coin) {
        double balance = 0;
        for (int i = 0; i < ACCOUNT_INFO_UPDATE_MAX_ATTEMPTS; i++) {
            AccountInformationObject accountInformationObject = binanceDirectApiService.getAccountInfo();
            List<BinanceBalanceObject> balances = accountInformationObject.getBalances().stream().filter(binanceBalanceObject -> binanceBalanceObject.getAsset().equalsIgnoreCase(coin)).collect(Collectors.toList());

            if (!CollectionUtils.isEmpty(balances)) {
                log.info("Current balance {}", balances.get(0));

                balance = balances.get(0).getFree();
                if (DecimalUtil.isLessOrEq(needBalance, balance)) {
                    // If make withdraw instantly, binance sometimes  shows error: User has insufficient balance
                    log.info("Balance is enough. Waiting {} seconds", WAIT_AFTER_BALANCE_CONFIRM_SECONDS);
                    ThreadUtil.safeSleep(1000 * WAIT_AFTER_BALANCE_CONFIRM_SECONDS);
                    return;
                }
            }
            ThreadUtil.safeSleep(1000 * ACCOUNT_INFO_UPDATE_DELAY_SECONDS);
        }
        throw new RuntimeException(String.format("Actual %s balance of (%.9f) is lower than requested withdrawal amount (%.9f)", coin, balance, needBalance));
    }
}
