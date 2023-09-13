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
import com.aa.binarb.service.binance.dto.ExchangeInfoSymbolObject;
import com.aa.binarb.service.binance.dto.MarginOrderResponse;
import com.aa.binarb.service.binance.dto.MarginTransferType;
import com.aa.binarb.service.binance.dto.MaxBorrowable;
import com.aa.binarb.service.binance.dto.OrderFill;
import com.aa.binarb.service.binance.dto.OrderType;
import com.aa.binarb.service.binance.dto.RepayRecords;
import com.aa.binarb.service.binance.dto.RepayStatus;
import com.aa.binarb.service.binance.dto.SideEffectType;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.util.DecimalUtil;
import com.aa.binarb.util.ThreadUtil;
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

    private static final int GET_REPAY_STATUS_MAX_ATTEMPTS = 10;

    public void loanCoin(SwapPosition position, Instrument instrument, double quantity) {
        String loanCoin = instrument.getBaseCurrency();
        double loanQuantity = DecimalUtil.floor(quantity, instrument.getBinanceExchangeStepSize());
        try {
            binanceDirectApiService.loan(loanCoin, loanQuantity);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.LOAN_DONE);
        } catch (Exception e) {
            log.error("Exception during loan coin", e);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.LOAN_FAILED);
        }
    }

    public boolean isLoanableAmount(Instrument instrument, double amount) {
        MaxBorrowable maxBorrowable = binanceDirectApiService.getMaxBorrowable(instrument.getBaseCurrency());
        boolean allowLoan = amount <= maxBorrowable.getAmount();
        if (!allowLoan) {
            log.info("Not enough loanable amount {}, max amount is {}", amount, maxBorrowable.getAmount());
        }
        return allowLoan;
    }

    public void repayCoin(SwapPosition position, Instrument instrument, double quantity, boolean withoutChangeStatus) {
        String repayCoin = instrument.getBaseCurrency();
        double repayQuantity = DecimalUtil.floor(quantity, instrument.getBinanceExchangeStepSize());
        log.info("Repay {} {}", repayCoin, repayQuantity);
        try {
            long txId = binanceDirectApiService.repay(repayCoin, repayQuantity);
            RepayStatus repayStatus = null;
            for (int i = 0; i < GET_REPAY_STATUS_MAX_ATTEMPTS; i++) {
                RepayRecords repayRecords = binanceDirectApiService.repayRecords(repayCoin, txId);
                if (repayRecords.getRows().size() > 0) {
                    repayStatus = repayRecords.getRows().get(0).getStatus();
                    if (repayStatus == RepayStatus.FAILED) {
                        throw new RuntimeException(String.format("Repay status of %s failed", repayCoin));
                    }  else if (repayStatus == RepayStatus.CONFIRMED) {
                        log.info("Repay confirmed");
                        break;
                    }
                }
                ThreadUtil.safeSleep(1000);
            }

            if (repayStatus != RepayStatus.CONFIRMED) {
                throw new RuntimeException(String.format("Repay status of %s is %s", repayCoin, repayStatus));
            }
            // if not repay after error
            if (!withoutChangeStatus) {
                // wait for repay done.
                updateBinanceExchangeStatus(position, BinanceExchangeStatus.REPAY_DONE);
            }
        } catch (Exception e) {
            log.error("Exception during repay coin", e);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.REPAY_FAILED);
        }
    }

    public void transferToMargin(SwapPosition position, Instrument instrument, double quantity) {
        try {
            ExchangeInfoSymbolObject exchangeInfoSymbolObject = binanceInstrumentsInfoService.getExchangeInfoSymbolObject(instrument.getPair());
            String coin = instrument.getBaseCurrency();
            double adjustedQuantity = DecimalUtil.precise(quantity, exchangeInfoSymbolObject.getBaseAssetPrecision());
            binanceDirectApiService.marginTransferCoin(coin, adjustedQuantity, MarginTransferType.FROM_MAIN_TO_MARGIN);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.TRANSFER_TO_MARGIN_DONE);
        } catch (Exception e) {
            log.error("Exception during transfer to margin", e);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.TRANSFER_TO_MARGIN_FAILED);
        }
    }

    public void transferFromMargin(SwapPosition position, Instrument instrument, double quantity) {
        try {
            ExchangeInfoSymbolObject exchangeInfoSymbolObject = binanceInstrumentsInfoService.getExchangeInfoSymbolObject(instrument.getPair());
            String coin = instrument.getQuoteCurrency();
            double adjustedQuantity = DecimalUtil.precise(quantity, exchangeInfoSymbolObject.getQuoteAssetPrecision());
            binanceDirectApiService.marginTransferCoin(coin, adjustedQuantity, MarginTransferType.FROM_MARGIN_TO_MAIN);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.TRANSFER_FROM_MARGIN_DONE);
        } catch (Exception e) {
            log.error("Exception during transfer from margin", e);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.TRANSFER_FROM_MARGIN_FAILED);
        }
    }


    public void binanceMarginSwap(SwapPosition position, SwapTransaction swapTransaction, Instrument instrument, double quantity) {
        MarginOrderResponse marginOrderResponse = null;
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
        MarginOrderResponse marginOrderResponse = null;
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

    private void updateBinanceExchangeStatus(SwapPosition swapPosition, BinanceExchangeStatus binanceExchangeStatus) {
        swapPositionRepository.updateBinanceExchangeStatus(swapPosition.getId(), binanceExchangeStatus);
        swapPosition.setBinanceExchangeStatus(binanceExchangeStatus);
    }
}
