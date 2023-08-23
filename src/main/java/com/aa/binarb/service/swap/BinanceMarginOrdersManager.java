package com.aa.binarb.service.swap;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.domain.PositionStatus;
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
import com.aa.binarb.service.binance.dto.ExchangeInfoSymbolObject;
import com.aa.binarb.service.binance.dto.MarginOrderResponse;
import com.aa.binarb.service.binance.dto.MarginTransferType;
import com.aa.binarb.service.binance.dto.OrderFill;
import com.aa.binarb.service.binance.dto.OrderType;
import com.aa.binarb.service.binance.dto.SideEffectType;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.util.DecimalUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.OrderSide;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class BinanceMarginOrdersManager {
    private final BinanceDirectApiService binanceDirectApiService;
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private final QuoteCurrencyHelper quoteCurrencyHelper;
    private final BinanceInstrumentsInfoService binanceInstrumentsInfoService;

    public void loanCoin(SwapPosition position, Instrument instrument, double quantity) {
        String loanCoin = instrument.getBaseCurrency();
        double loanQuantity = DecimalUtil.floor(quantity, instrument.getBinanceExchangeStepSize());
        try {
            binanceDirectApiService.loan(loanCoin, loanQuantity);
            position.setBinanceExchangeStatus(BinanceExchangeStatus.LOAN_DONE);
        } catch (Exception e) {
            log.error("Exception during loan coin", e);
            position.setBinanceExchangeStatus(BinanceExchangeStatus.LOAN_FAILED);
        }
    }

    public void repayCoin(SwapPosition position, Instrument instrument, double quantity, boolean withoutChangeStatus) {
        String repayCoin = instrument.getBaseCurrency();
        double repayQuantity = DecimalUtil.floor(quantity, instrument.getBinanceExchangeStepSize());
        log.info("Repay {} {}", repayCoin, repayQuantity);
        try {
            binanceDirectApiService.repay(repayCoin, repayQuantity);
            // if not repay after error
            if (!withoutChangeStatus) {
                position.setBinanceExchangeStatus(BinanceExchangeStatus.REPAY_DONE);
            }
        } catch (Exception e) {
            log.error("Exception during repay coin", e);
            position.setBinanceExchangeStatus(BinanceExchangeStatus.REPAY_FAILED);
        }
    }

    public void transferToMargin(SwapPosition position, Instrument instrument, double quantity) {
        try {
            ExchangeInfoSymbolObject exchangeInfoSymbolObject = binanceInstrumentsInfoService.getExchangeInfoSymbolObject(instrument.getPair());
            String coin = instrument.getBaseCurrency();
            double adjustedQuantity = DecimalUtil.precise(quantity, exchangeInfoSymbolObject.getBaseAssetPrecision());
            binanceDirectApiService.marginTransferCoin(coin, adjustedQuantity, MarginTransferType.FROM_MAIN_TO_MARGIN);
            position.setBinanceExchangeStatus(BinanceExchangeStatus.TRANSFER_TO_MARGIN_DONE);
        } catch (Exception e) {
            log.error("Exception during transfer to margin", e);
            position.setBinanceExchangeStatus(BinanceExchangeStatus.TRANSFER_TO_MARGIN_FAILED);
        }
    }

    public void transferFromMargin(SwapPosition position, Instrument instrument, double quantity) {
        try {
            ExchangeInfoSymbolObject exchangeInfoSymbolObject = binanceInstrumentsInfoService.getExchangeInfoSymbolObject(instrument.getPair());
            String coin = instrument.getQuoteCurrency();
            double adjustedQuantity = DecimalUtil.precise(quantity, exchangeInfoSymbolObject.getQuoteAssetPrecision());
            binanceDirectApiService.marginTransferCoin(coin, adjustedQuantity, MarginTransferType.FROM_MARGIN_TO_MAIN);
            position.setBinanceExchangeStatus(BinanceExchangeStatus.TRANSFER_FROM_MARGIN_DONE);
        } catch (Exception e) {
            log.error("Exception during transfer from margin", e);
            position.setBinanceExchangeStatus(BinanceExchangeStatus.TRANSFER_FROM_MARGIN_FAILED);
        }
    }


    public void fireBinanceMarginExitTransaction(SwapPosition position, Instrument instrument) {

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());
        double quantity = DecimalUtil.floor(entryTransaction.getActualAmountOut(), instrument.getBinanceExchangeStepSize());

        SwapTransaction binanceExitOrderTransaction = new SwapTransaction(quantity,null, TransactionType.BINANCE_CEX_EXECUTION,
                position.getInstrument());
        binanceExitOrderTransaction.setPositionId(position.getId());
        swapTransactionRepository.save(binanceExitOrderTransaction);
        position.setExitTransactionId(binanceExitOrderTransaction.getId());
        MarginOrderResponse marginOrderResponse = null;

        try {
            log.info("Send order for {} with qty: {}", instrument.getPair(), quantity);
            marginOrderResponse = binanceDirectApiService.marginOrder(instrument.getPair(), OrderSide.SELL, OrderType.MARKET, quantity, null, SideEffectType.NO_SIDE_EFFECT);
            binanceExitOrderTransaction.setActualAmountOut(marginOrderResponse.getCummulativeQuoteQty());
            binanceExitOrderTransaction.setExecutionPrice(marginOrderResponse.getPrice());
            setStatusAndSave(binanceExitOrderTransaction, TransactionStatus.FINISHED);
        } catch (Exception e) {
            binanceExitOrderTransaction.setErrorReason(e.getMessage());
            log.error("Exception in open margin order", e);
        }

        if (marginOrderResponse == null || !marginOrderResponse.getStatus().equals(OrderStatus.FILLED)) {
            setStatusAndSave(binanceExitOrderTransaction, TransactionStatus.ERROR);
            log.info("Order is not filled, attempt to repay loan");
            repayCoin(position, instrument, entryTransaction.getActualAmountOut(), true);
            position.setBinanceExchangeStatus(BinanceExchangeStatus.EXCHANGE_FAILED);
        } else {
            position.setBinanceExchangeStatus(BinanceExchangeStatus.EXCHANGE_DONE);
        }
    }

    private void setStatusAndSave(SwapTransaction swapTransaction, TransactionStatus status) {
        swapTransaction.setStatus(status);
        swapTransactionRepository.save(swapTransaction);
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
