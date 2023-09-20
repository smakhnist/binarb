package com.aa.binarb.service.swap;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;

import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.binance.OrderStatus;

import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.OrderResponse;
import com.aa.binarb.service.binance.dto.MaxBorrowable;
import com.aa.binarb.service.binance.dto.OrderFill;
import com.aa.binarb.service.binance.dto.OrderType;
import com.aa.binarb.service.binance.dto.SideEffectType;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;

import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.ira.pure.execution.api.OrderSide;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class BinanceMarginOrdersManager extends AbstractBinanceOrdersManager {


    public BinanceMarginOrdersManager(BinanceDirectApiService binanceDirectApiService,
                                      SwapPositionRepository swapPositionRepository,
                                      SwapTransactionRepository swapTransactionRepository,
                                      QuoteCurrencyHelper quoteCurrencyHelper,
                                      BinanceInstrumentsInfoService binanceInstrumentsInfoService) {
        super(binanceDirectApiService, swapPositionRepository,
                swapTransactionRepository, quoteCurrencyHelper, binanceInstrumentsInfoService);
    }

    public void binanceMarginSwap(SwapPosition position, SwapTransaction swapTransaction, Instrument instrument, double quantity) {
        OrderResponse marginOrderResponse = null;
        try {
            log.info("Send order for {} with qty: {}", instrument.getPair(), quantity);
            marginOrderResponse = binanceDirectApiService.marginOrder(instrument.getPair(), OrderSide.SELL, OrderType.MARKET, quantity, null, SideEffectType.MARGIN_BUY);
            swapTransaction.setActualAmountOut(marginOrderResponse.getCummulativeQuoteQty());
            swapTransaction.setExecutionPrice(marginOrderResponse.getPrice());
        } catch (Exception e) {
            swapTransaction.setErrorReason(e.getMessage());
            log.error("Exception in open margin order", e);
        }

        if (marginOrderResponse == null || !marginOrderResponse.getStatus().equals(OrderStatus.FILLED)) {
            setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.EXCHANGE_FAILED);
            log.info("Order is not filled");
        } else {
            SwapCoreInfo swapCoreInfo = new SwapCoreInfo();
            swapCoreInfo.setFeeUsd(calculateExchangeCommissionsUsd(marginOrderResponse));
            swapTransaction.setSwapCoreInfo(swapCoreInfo);
            setStatusAndSave(swapTransaction, TransactionStatus.FINISHED);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.EXCHANGE_DONE);
        }
    }

    public void binanceMarginRevertPosition(SwapPosition position, SwapTransaction swapTransaction, Instrument instrument) {
        OrderResponse marginOrderResponse = null;
        try {
            log.info("Send order for {} with qty: {}", instrument.getPair(), swapTransaction.getActualAmountOut());
            marginOrderResponse = binanceDirectApiService.marginOrder(instrument.getPair(), OrderSide.BUY, OrderType.MARKET, null, swapTransaction.getActualAmountOut(), SideEffectType.AUTO_REPAY);

        } catch (Exception e) {
            log.error("Exception in open reverse margin order", e);
        }

        if (marginOrderResponse == null || !marginOrderResponse.getStatus().equals(OrderStatus.FILLED)) {
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.REVERSE_POSITION_FAILED);
            log.info("Reverse order is not filled");
        } else {
            swapTransaction.getSwapCoreInfo().setFeeUsd(swapTransaction.getSwapCoreInfo().getFeeUsd() + calculateExchangeCommissionsUsd(marginOrderResponse));
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.REVERSE_POSITION_DONE);
        }
    }




}
