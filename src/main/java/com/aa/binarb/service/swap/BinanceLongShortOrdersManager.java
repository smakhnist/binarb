package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionFinishedHandler;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.binance.OrderStatus;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.CrossMarginDataObject;
import com.aa.binarb.service.binance.dto.MarginOrderResponse;
import com.aa.binarb.service.binance.dto.OrderFill;
import com.aa.binarb.service.binance.dto.OrderType;
import com.aa.binarb.service.binance.dto.SideEffectType;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.util.DecimalUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.OrderSide;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class BinanceLongShortOrdersManager {
    private final BinanceDirectApiService binanceDirectApiService;
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private final QuoteCurrencyHelper quoteCurrencyHelper;
    private final BinanceInstrumentsInfoService binanceInstrumentsInfoService;

    public SwapTransaction openPosition(SwapPosition position, double requestedPrice, Instrument instrument, double requestedQuoteQuantity, OrderSide orderSide, TransactionFinishedHandler transactionFinishedHandler) {
        Double quantity = OrderSide.SELL.equals(orderSide) ? DecimalUtil.floor(requestedQuoteQuantity / requestedPrice, instrument.getBinanceExchangeStepSize()) : null;

        Double quoteQuantity = OrderSide.BUY.equals(orderSide) ? requestedQuoteQuantity : null;

        String loanCoin = OrderSide.BUY.equals(orderSide) ? instrument.getQuoteCurrency() : instrument.getBaseCurrency();
        double loanQuantity = OrderSide.BUY.equals(orderSide) ? quoteQuantity : quantity;

        SwapTransaction swapTransaction = new SwapTransaction(0.0, null, TransactionType.BINANCE_MARGIN_OPEN, instrument.getPair());

        swapTransaction.setTransactionFinishedHandler(transactionFinishedHandler);
        swapTransaction.setRequestedPrice(requestedPrice);
        swapTransaction.setPositionId(position.getId());
        swapTransactionRepository.save(swapTransaction);

        position.setEntryTransactionId(swapTransaction.getId());
        swapPositionRepository.save(position);
        MarginOrderResponse marginOrderResponse;;

        try {
            binanceDirectApiService.loan(loanCoin, loanQuantity);
        } catch (Exception e) {
            swapTransaction.setErrorReason(e.getMessage());
            log.error("Exception during loan asset", e);
            setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
            return swapTransaction;
        }

        try {
            log.info("Send order for {} with qty: {}", instrument.getPair(), quantity);
            marginOrderResponse = binanceDirectApiService.marginOrder(instrument.getPair(), orderSide, OrderType.MARKET, quantity, quoteQuantity, SideEffectType.NO_SIDE_EFFECT);
        } catch (Exception e) {
            binanceDirectApiService.repay(loanCoin, loanQuantity);
            swapTransaction.setErrorReason(e.getMessage());
            log.error("Exception during open margin order", e);
            setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
            return swapTransaction;
        }

        if (!marginOrderResponse.getStatus().equals(OrderStatus.FILLED))  {
            binanceDirectApiService.repay(loanCoin, loanQuantity);
            String error = String.format("Order status is not FILLED. Status %s", marginOrderResponse.getStatus());
            log.error(error);
            swapTransaction.setErrorReason(error);
            setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
            return swapTransaction;
        }

        log.info("Order FILLED. OrigQty: {}, quoteQty {}, requested qty: {}", marginOrderResponse.getOrigQty(), marginOrderResponse.getCummulativeQuoteQty(), quantity);

        SwapCoreInfo swapCoreInfo = new SwapCoreInfo();
        swapCoreInfo.setFeeUsd(calculateExchangeCommissionsUsd(marginOrderResponse));

        swapTransaction.setSwapCoreInfo(swapCoreInfo);
        swapTransaction.setRequestedAmountIn(marginOrderResponse.getCummulativeQuoteQty());
        swapTransaction.setActualAmountOut(marginOrderResponse.getOrigQty());
        double price = marginOrderResponse.getCummulativeQuoteQty() / marginOrderResponse.getOrigQty();
        swapTransaction.setExecutionPrice(price);
        swapTransaction.setFinishDate(NtpDateProvider.getAsDate());

        setStatusAndSave(swapTransaction, TransactionStatus.FINISHED);

        return swapTransaction;
    }

    public void closePosition(SwapPosition position, double requestedPrice, String pair, double quantity, OrderSide orderSide, TransactionFinishedHandler transactionFinishedHandler) {
        SwapTransaction swapTransaction = new SwapTransaction(quantity, null, TransactionType.BINANCE_MARGIN_CLOSE, pair);
        swapTransaction.setPositionId(position.getId());
        swapTransaction.setTransactionFinishedHandler(transactionFinishedHandler);
        swapTransaction.setRequestedPrice(requestedPrice);
        swapTransactionRepository.save(swapTransaction);

        position.setExitTransactionId(swapTransaction.getId());
        swapPositionRepository.save(position);
        MarginOrderResponse marginOrderResponse;

        try {
            marginOrderResponse = binanceDirectApiService.marginOrder(pair, orderSide, OrderType.MARKET, quantity, null, SideEffectType.AUTO_REPAY);
        } catch (Exception e) {
            swapTransaction.setErrorReason(e.getMessage());
            log.error("Exception during close margin order", e);
            setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
            return;
        }

        if (!marginOrderResponse.getStatus().equals(OrderStatus.FILLED))  {
            String error = String.format("Order status is not FILLED. Status %s", marginOrderResponse.getStatus());
            log.error(error);
            swapTransaction.setErrorReason(error);
            setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
            return;
        }
        SwapCoreInfo swapCoreInfo = new SwapCoreInfo();
        double exchangeFeeUsd = calculateExchangeCommissionsUsd(marginOrderResponse);
        double interestFeeUsd = calculateInterestFeeUsd(pair, marginOrderResponse);
        swapCoreInfo.setFeeUsd(exchangeFeeUsd + interestFeeUsd);


        swapTransaction.setSwapCoreInfo(swapCoreInfo);
        swapTransaction.setActualAmountOut(marginOrderResponse.getCummulativeQuoteQty());
        double price = marginOrderResponse.getCummulativeQuoteQty() / marginOrderResponse.getOrigQty();
        swapTransaction.setExecutionPrice(price);
        swapTransaction.setFinishDate(NtpDateProvider.getAsDate());

        setStatusAndSave(swapTransaction, TransactionStatus.FINISHED);
    }

    private void setStatusAndSave(SwapTransaction swapTransaction, TransactionStatus status) {
        swapTransaction.setStatus(status);
        swapTransactionRepository.save(swapTransaction);
        swapTransaction.getTransactionFinishedHandler().onFinish(swapPositionRepository, swapTransaction);
    }

    private double calculateExchangeCommissionsUsd(MarginOrderResponse marginOrderResponse) {
        double totalUsdCommissions = 0;
        for (OrderFill orderFill : marginOrderResponse.getFills()) {
            totalUsdCommissions += orderFill.getCommission() * quoteCurrencyHelper.getQuoteCurrencyPrice(orderFill.getCommissionAsset());
        }
        return totalUsdCommissions;
    }

    private double calculateInterestFeeUsd(String pair, MarginOrderResponse marginOrderResponse) {
        String coin = InstrumentUtil.getBaseCurrency(pair);
        String quote = InstrumentUtil.getQuoteCurrency(pair);
        CrossMarginDataObject crossMarginDataObject = binanceInstrumentsInfoService.getMarginCoinInfo(coin);
        double fee = (marginOrderResponse.getCummulativeQuoteQty() / 100) * crossMarginDataObject.getDailyInterest();
        return fee * quoteCurrencyHelper.getQuoteCurrencyPrice(quote);
    }
}
