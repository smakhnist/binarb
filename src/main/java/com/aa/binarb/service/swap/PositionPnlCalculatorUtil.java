package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.spring.ApplicationContextProvider;

public class PositionPnlCalculatorUtil {
    private PositionPnlCalculatorUtil() {
    }

    public static void calculateAndSetPnlAndPnlUsd(SwapPosition swapPosition){
        // setPnl
        SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
        SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
        SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
        double pnl = exitTransaction.getActualAmountOut() - entryTransaction.getRequestedAmountIn();
        swapPosition.setPnl(pnl);

        // set quoteCurrencyUsd and pnlUsd
        Double quoteCurrencyPrice = getQuoteCurrencyPriceForPair(swapPosition.getInstrument());
        if (quoteCurrencyPrice != null) { //
            swapPosition.setQuoteCurrencyUsd(quoteCurrencyPrice);
            swapPosition.setPnlUsd(pnl * quoteCurrencyPrice);
        }
    }

    public static void calculateAndSetDexArbPnlUsd(SwapPosition swapPosition) {
        SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
        SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
        double pnl = entryTransaction.getActualAmountOut() - entryTransaction.getRequestedAmountIn();
        swapPosition.setPnl(pnl);

        // set quoteCurrencyUsd and pnlUsd
        Double quoteCurrencyPrice = getQuoteCurrencyPriceForPair(swapPosition.getInstrument());
        if (quoteCurrencyPrice != null) { //
            swapPosition.setQuoteCurrencyUsd(quoteCurrencyPrice);
            swapPosition.setPnlUsd(pnl * quoteCurrencyPrice);
        }
    }

    public static double calculateBinanceCexFeeUsd(SwapPosition swapPosition, double binanceExchangeFeePercent) {
        SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
        SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
        assert exitTransaction.getTransactionType() == TransactionType.BINANCE_CEX_EXECUTION;
        Double quoteCurrencyPrice = getQuoteCurrencyPriceForPair(swapPosition.getInstrument());
        if (quoteCurrencyPrice != null) {
            return exitTransaction.getActualAmountOut() * binanceExchangeFeePercent * 0.01 * quoteCurrencyPrice;
        } else {
            return 0.0;
        }
    }

    public static Double getQuoteCurrencyPriceForPair(String pair) {
        String quoteCurrency = InstrumentUtil.getQuoteCurrency(pair);
        QuoteCurrencyHelper quoteCurrencyHelper = ApplicationContextProvider.get().getBean(QuoteCurrencyHelper.class);
        return quoteCurrencyHelper.getQuoteCurrencyPrice(quoteCurrency);
    }

    public static Double getBaseCurrencyPriceForPair(String pair) {
        String baseCurrency = InstrumentUtil.getBaseCurrency(pair);
        QuoteCurrencyHelper quoteCurrencyHelper = ApplicationContextProvider.get().getBean(QuoteCurrencyHelper.class);
        return quoteCurrencyHelper.getQuoteCurrencyPrice(baseCurrency);
    }
}
