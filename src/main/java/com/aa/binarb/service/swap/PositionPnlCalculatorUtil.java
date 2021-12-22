package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.databank.DatabankService;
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
        String pair = swapPosition.getInstrument();
        String quoteCurrency = Instrument.getQuoteCurrency(pair);
        DatabankService databankService = ApplicationContextProvider.get().getBean(DatabankService.class);
        Double quoteCurrencyPrice = QuoteCurrencyHelper.getQuoteCurrencyPrice(databankService, quoteCurrency);
        if (quoteCurrencyPrice != null) {
            swapPosition.setQuoteCurrencyUsd(quoteCurrencyPrice);
            swapPosition.setPnlUsd(pnl * quoteCurrencyPrice);
        }
    }
}
