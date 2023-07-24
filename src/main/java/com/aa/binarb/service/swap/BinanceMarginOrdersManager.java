package com.aa.binarb.service.swap;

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
import com.aa.binarb.service.binance.dto.MarginOrderResponse;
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
            position.setPositionStatus(PositionStatus.BINANCE_LOAN_DONE);
        } catch (Exception e) {
            log.error("Exception during loan coin", e);
            position.setPositionStatus(PositionStatus.BINANCE_LOAN_FAILED);
        }
    }

    public void repayCoin(SwapPosition position, Instrument instrument, double quantity) {
        String repayCoin = instrument.getBaseCurrency();
        double repayQuantity = DecimalUtil.floor(quantity, instrument.getBinanceExchangeStepSize());
        try {
            binanceDirectApiService.repay(repayCoin, repayQuantity);
            position.setPositionStatus(PositionStatus.BINANCE_REPAY_DONE);
        } catch (Exception e) {
            log.error("Exception during repay coin", e);
            position.setPositionStatus(PositionStatus.BINANCE_REPAY_FAILED);
        }
    }

    public SwapTransaction openPosition(SwapPosition position, double requestedPrice, Instrument instrument, double requestedQuoteQuantity, OrderSide orderSide, TransactionFinishedHandler transactionFinishedHandler) {
        return null;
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
