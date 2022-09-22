package com.aa.binarb.service.swap;

import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.binance.OrderStatus;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.MarginOrderResponse;
import com.aa.binarb.service.binance.dto.OrderFill;
import com.aa.binarb.service.binance.dto.OrderType;
import com.aa.binarb.service.binance.dto.SideEffectType;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.OrderSide;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class BinanceMarginOrdersManager {
    BinanceDirectApiService binanceDirectApiService;
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private final QuoteCurrencyHelper quoteCurrencyHelper;

    public SwapTransaction openPosition(String pair, double quantity, OrderSide orderSide, TransactionFinishedHandler transactionFinishedHandler) {
        SwapTransaction swapTransaction = new SwapTransaction(quantity, null, TransactionType.BINANCE_MARGIN_OPEN, pair);
        swapTransaction.setTransactionFinishedHandler(transactionFinishedHandler);
        MarginOrderResponse marginOrderResponse;
        try {
            marginOrderResponse = binanceDirectApiService.marginOrder(pair, orderSide, OrderType.MARKET, null, quantity, SideEffectType.MARGIN_BUY);
        } catch (Exception e) {
            swapTransaction.setStatus(TransactionStatus.ERROR);
            swapTransaction.setErrorReason(e.getMessage());
            log.error("Exception during open margin order", e);
            swapTransactionRepository.save(swapTransaction);
            return swapTransaction;
        }

        if (!marginOrderResponse.getStatus().equals(OrderStatus.FILLED))  {
            String error = String.format("Order status is not FILLED. Status %s", marginOrderResponse.getStatus());
            log.error(error);
            swapTransaction.setStatus(TransactionStatus.ERROR);
            swapTransaction.setErrorReason(error);
            swapTransactionRepository.save(swapTransaction);
            return swapTransaction;
        }

        swapTransaction.setStatus(TransactionStatus.FINISHED);
        swapTransaction.setSwapCoreInfo(calculateCommissions(marginOrderResponse));
        swapTransaction.setActualAmountOut(marginOrderResponse.getOrigQty());
        double price = marginOrderResponse.getOrigQty() / marginOrderResponse.getCummulativeQuoteQty();
        swapTransaction.setExecutionPrice(price);
        swapTransaction.setFinishDate(NtpDateProvider.getAsDate());
        swapTransactionRepository.save(swapTransaction);
        swapTransaction.getTransactionFinishedHandler().onFinish(swapPositionRepository, swapTransaction);
        return swapTransaction;
    }

    public SwapTransaction closePosition(String pair, double quantity, OrderSide orderSide, TransactionFinishedHandler transactionFinishedHandler) {
        SwapTransaction swapTransaction = new SwapTransaction(quantity, null, TransactionType.BINANCE_MARGIN_CLOSE, pair);
        swapTransaction.setTransactionFinishedHandler(transactionFinishedHandler);
        MarginOrderResponse marginOrderResponse;

        try {
            marginOrderResponse = binanceDirectApiService.marginOrder(pair, orderSide, OrderType.MARKET, quantity, null, SideEffectType.AUTO_REPAY);
        } catch (Exception e) {
            swapTransaction.setStatus(TransactionStatus.ERROR);
            swapTransaction.setErrorReason(e.getMessage());
            log.error("Exception during close margin order", e);
            swapTransactionRepository.save(swapTransaction);
            return swapTransaction;
        }

        if (!marginOrderResponse.getStatus().equals(OrderStatus.FILLED))  {
            String error = String.format("Order status is not FILLED. Status %s", marginOrderResponse.getStatus());
            log.error(error);
            swapTransaction.setStatus(TransactionStatus.ERROR);
            swapTransaction.setErrorReason(error);
            swapTransactionRepository.save(swapTransaction);
            return swapTransaction;
        }

        swapTransaction.setStatus(TransactionStatus.FINISHED);
        swapTransaction.setSwapCoreInfo(calculateCommissions(marginOrderResponse));
        swapTransaction.setActualAmountOut(marginOrderResponse.getOrigQty());
        double price = marginOrderResponse.getOrigQty() / marginOrderResponse.getCummulativeQuoteQty();
        swapTransaction.setExecutionPrice(price);
        swapTransaction.setFinishDate(NtpDateProvider.getAsDate());

        swapTransactionRepository.save(swapTransaction);
        return swapTransaction;
    }

    private SwapCoreInfo calculateCommissions(MarginOrderResponse marginOrderResponse) {
        double totalUsdCommissions = 0;
        for (OrderFill orderFill : marginOrderResponse.getFills()) {
            totalUsdCommissions += orderFill.getCommission() * quoteCurrencyHelper.getQuoteCurrencyPrice(orderFill.getCommissionAsset());
        }
        SwapCoreInfo swapCoreInfo = new SwapCoreInfo();
        swapCoreInfo.setFeeUsd(totalUsdCommissions);
        return swapCoreInfo;
    }
}
