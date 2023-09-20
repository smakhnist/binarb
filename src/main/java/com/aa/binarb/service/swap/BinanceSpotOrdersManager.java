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
import com.aa.binarb.service.binance.dto.OrderType;
import com.aa.binarb.service.binance.dto.SideEffectType;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.service.swap.AbstractBinanceOrdersManager;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.ira.pure.execution.api.OrderSide;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class BinanceSpotOrdersManager extends AbstractBinanceOrdersManager {

    public BinanceSpotOrdersManager(BinanceDirectApiService binanceDirectApiService,
                                    SwapPositionRepository swapPositionRepository,
                                    SwapTransactionRepository swapTransactionRepository,
                                    QuoteCurrencyHelper quoteCurrencyHelper,
                                    BinanceInstrumentsInfoService binanceInstrumentsInfoService) {
        super(binanceDirectApiService, swapPositionRepository,
                swapTransactionRepository, quoteCurrencyHelper, binanceInstrumentsInfoService);

    }

    public void binanceSpotSwap(SwapPosition position, SwapTransaction swapTransaction, Instrument instrument, double quantity) {
        OrderResponse spotOrderResponse = null;
        try {
            log.info("Send order for {} with qty: {}", instrument.getPair(), quantity);
            spotOrderResponse = binanceDirectApiService.spotOrder(instrument.getPair(), OrderSide.SELL, OrderType.MARKET, quantity, null);
            swapTransaction.setActualAmountOut(spotOrderResponse.getCummulativeQuoteQty());
            swapTransaction.setExecutionPrice(spotOrderResponse.getPrice());
        } catch (Exception e) {
            swapTransaction.setErrorReason(e.getMessage());
            log.error("Exception in open margin order", e);
        }

        if (spotOrderResponse == null || !spotOrderResponse.getStatus().equals(OrderStatus.FILLED)) {
            setStatusAndSave(swapTransaction, TransactionStatus.ERROR);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.EXCHANGE_FAILED);
            log.info("Order is not filled");
        } else {
            SwapCoreInfo swapCoreInfo = new SwapCoreInfo();
            swapCoreInfo.setFeeUsd(calculateExchangeCommissionsUsd(spotOrderResponse));
            swapTransaction.setSwapCoreInfo(swapCoreInfo);
            setStatusAndSave(swapTransaction, TransactionStatus.FINISHED);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.EXCHANGE_DONE);
        }
    }

    public void binanceSpotRevertPosition(SwapPosition position, SwapTransaction swapTransaction, Instrument instrument) {
        OrderResponse spotOrderResponse = null;
        try {
            log.info("Send order for {} with qty: {}", instrument.getPair(), swapTransaction.getActualAmountOut());
            spotOrderResponse = binanceDirectApiService.spotOrder(instrument.getPair(), OrderSide.BUY, OrderType.MARKET, null, swapTransaction.getActualAmountOut());

        } catch (Exception e) {
            log.error("Exception in open reverse spot order", e);
        }

        if (spotOrderResponse == null || !spotOrderResponse.getStatus().equals(OrderStatus.FILLED)) {
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.REVERSE_POSITION_FAILED);
            log.info("Reverse order is not filled");
        } else {

            try {
                log.info("Transfer to margin {} qty: {}", instrument.getPair(), spotOrderResponse.getOrigQty());
                transferToMargin(position, instrument, spotOrderResponse.getOrigQty(),false);

                log.info("Repay {} qty: {}", instrument.getPair(), spotOrderResponse.getOrigQty());
                repayCoin(position, instrument, spotOrderResponse.getOrigQty(),false);

            } catch (Exception e) {
                log.error("Exception in reverse spot order", e);
            }

            swapTransaction.getSwapCoreInfo().setFeeUsd(swapTransaction.getSwapCoreInfo().getFeeUsd() + calculateExchangeCommissionsUsd(spotOrderResponse));
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.REVERSE_POSITION_DONE);
        }
    }


}
