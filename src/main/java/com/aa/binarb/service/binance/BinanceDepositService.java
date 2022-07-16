package com.aa.binarb.service.binance;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.VoidPositionStatusHandler;
import com.aa.binarb.exception.ObjectNotFoundException;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.DepositHistoryObject;
import com.aa.binarb.service.blockchain.BlockchainTransferService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class BinanceDepositService {

    private static final int DEPOSIT_STATUS_UPDATE_DELAY_SECONDS = 10;

    private final BinanceDirectApiService binanceDirectApiService;
    private final BlockchainTransferService blockchainTransferService;

    private final List<SwapTransaction> pendingTransactions = new ArrayList<>();
    private final Map<String, SwapPosition> positions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();

    @Value("${binance.deposit.wallet}")
    private String binanceDepositWallet;

    @PostConstruct
    private void schedule() {
        scheduledExecutorService.scheduleAtFixedRate(() -> {
            try {
                synchronized (pendingTransactions) {
                    for (Iterator<SwapTransaction> iterator = pendingTransactions.iterator(); iterator.hasNext(); ) {
                        SwapTransaction swapTransaction = iterator.next();
                        if (swapTransaction.getTransactionHash() != null) { // if transaction sended
                            String txHash = swapTransaction.getTransactionHash();
                            try {
                                DepositHistoryObject depositHistoryObject = binanceDirectApiService.getDepositUpdate(txHash);
                                DepositStatus depositStatus = DepositStatus.fromCode(depositHistoryObject.getStatus());
                                if (depositStatus.equals(DepositStatus.SUCCESS)) {
                                    iterator.remove();
                                    SwapPosition swapPosition = positions.remove(swapTransaction.getPositionId());
                                    swapPosition.setPositionStatus(PositionStatus.BINANCE_DEPOSIT_DONE);
                                }
                            } catch (ObjectNotFoundException e) {
                                // nothing. It's ok
                            } catch (Exception e) {
                                log.error("Unable to execute scheduled task for tx '{}'", txHash, e);
                            }
                        }

                        if (swapTransaction.getStatus().isError()) {
                            iterator.remove();
                            SwapPosition swapPosition = positions.remove(swapTransaction.getPositionId());
                            swapPosition.setPositionStatus(PositionStatus.BINANCE_DEPOSIT_FAILED);
                        }
                    }
                }
            } catch (Exception e) {
                log.error("Exception during schedule deposit service", e);
            }
        }, 0, DEPOSIT_STATUS_UPDATE_DELAY_SECONDS, TimeUnit.SECONDS);
    }

    public SwapTransaction deposit(SwapPosition swapPosition, Instrument instrument, double transferAmount) {
        SwapTransaction binanceTransferTransaction = blockchainTransferService.transfer(swapPosition.getId(), binanceDepositWallet, instrument.getPrimaryDexTokenId(),
                instrument.getPair(), transferAmount, TransactionType.BINANCE_TRANSFER, new VoidPositionStatusHandler());

        positions.put(swapPosition.getId(), swapPosition);
        pendingTransactions.add(binanceTransferTransaction);
        return binanceTransferTransaction;
    }
}
