package com.aa.binarb.service.swap;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.ExchangeInfoSymbolObject;
import com.aa.binarb.service.binance.dto.LoanRepayRecords;
import com.aa.binarb.service.binance.dto.LoanRepayStatus;
import com.aa.binarb.service.binance.dto.MarginTransferType;
import com.aa.binarb.service.binance.dto.MaxBorrowable;
import com.aa.binarb.service.binance.dto.OrderFill;
import com.aa.binarb.service.binance.dto.OrderResponse;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.util.DecimalUtil;
import com.aa.binarb.util.ThreadUtil;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public abstract class AbstractBinanceOrdersManager {
    protected final BinanceDirectApiService binanceDirectApiService;
    protected final SwapTransactionRepository swapTransactionRepository;
    protected final SwapPositionRepository swapPositionRepository;
    protected final QuoteCurrencyHelper quoteCurrencyHelper;
    protected final BinanceInstrumentsInfoService binanceInstrumentsInfoService;

    public AbstractBinanceOrdersManager(BinanceDirectApiService binanceDirectApiService,
                                        SwapPositionRepository swapPositionRepository,
                                        SwapTransactionRepository swapTransactionRepository,
                                        QuoteCurrencyHelper quoteCurrencyHelper,
                                        BinanceInstrumentsInfoService binanceInstrumentsInfoService) {
        this.binanceDirectApiService = binanceDirectApiService;
        this.swapTransactionRepository = swapTransactionRepository;
        this.swapPositionRepository = swapPositionRepository;
        this.quoteCurrencyHelper = quoteCurrencyHelper;
        this.binanceInstrumentsInfoService = binanceInstrumentsInfoService;
    }

    private static final int GET_LOAN_REPAY_STATUS_MAX_ATTEMPTS = 10;

    public void loanCoin(SwapPosition position, Instrument instrument, double quantity) {
        String loanCoin = instrument.getBaseCurrency();
        double loanQuantity = DecimalUtil.floor(quantity, instrument.getBinanceExchangeStepSize());
        log.info("Loan {} {}", loanCoin, loanQuantity);
        try {
            long txId = binanceDirectApiService.loan(loanCoin, loanQuantity);
            LoanRepayStatus loanStatus = null;

            for (int i = 0; i < GET_LOAN_REPAY_STATUS_MAX_ATTEMPTS; i++) {
                LoanRepayRecords loanRecords = binanceDirectApiService.loanRecords(loanCoin, txId);
                if (loanRecords.getRows().size() > 0) {
                    loanStatus = loanRecords.getRows().get(0).getStatus();
                    if (loanStatus == LoanRepayStatus.FAILED) {
                        throw new RuntimeException(String.format("Loan status of %s failed", loanCoin));
                    } else if (loanStatus == LoanRepayStatus.CONFIRMED) {
                        break;
                    }
                }
                ThreadUtil.safeSleep(1000);
            }
            if (loanStatus != LoanRepayStatus.CONFIRMED) {
                throw new RuntimeException(String.format("Loan status of %s is %s", loanCoin, loanStatus));
            }
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.LOAN_DONE);
        } catch (Exception e) {
            log.error("Exception during loan coin", e);
            updateBinanceExchangeStatus(position, BinanceExchangeStatus.LOAN_FAILED);
        }
    }

    public void repayCoin(SwapPosition position, Instrument instrument, double quantity, boolean withChangeStatus) {
        String repayCoin = instrument.getBaseCurrency();
        double repayQuantity = DecimalUtil.floor(quantity, instrument.getBinanceExchangeStepSize());
        log.info("Repay {} {}", repayCoin, repayQuantity);
        try {
            long txId = binanceDirectApiService.repay(repayCoin, repayQuantity);
            LoanRepayStatus repayStatus = null;
            for (int i = 0; i < GET_LOAN_REPAY_STATUS_MAX_ATTEMPTS; i++) {
                LoanRepayRecords repayRecords = binanceDirectApiService.repayRecords(repayCoin, txId);
                if (repayRecords.getRows().size() > 0) {
                    repayStatus = repayRecords.getRows().get(0).getStatus();
                    if (repayStatus == LoanRepayStatus.FAILED) {
                        throw new RuntimeException(String.format("Repay status of %s failed", repayCoin));
                    }  else if (repayStatus == LoanRepayStatus.CONFIRMED) {
                        log.info("Repay confirmed");
                        break;
                    }
                }
                ThreadUtil.safeSleep(1000);
            }

            if (repayStatus != LoanRepayStatus.CONFIRMED) {
                throw new RuntimeException(String.format("Repay status of %s is %s", repayCoin, repayStatus));
            }
            // if not repay after error
            if (withChangeStatus) {
                // wait for repay done.
                updateBinanceExchangeStatus(position, BinanceExchangeStatus.REPAY_DONE);
            }
        } catch (Exception e) {
            log.error("Exception during repay coin", e);
            if (withChangeStatus) {
                updateBinanceExchangeStatus(position, BinanceExchangeStatus.REPAY_FAILED);
            } else {
                throw e;
            }
        }
    }

    public void transferToMargin(SwapPosition position, Instrument instrument, double quantity, boolean withChangeStatus) {
        try {
            ExchangeInfoSymbolObject exchangeInfoSymbolObject = binanceInstrumentsInfoService.getExchangeInfoSymbolObject(instrument.getPair());
            String coin = instrument.getBaseCurrency();
            double adjustedQuantity = DecimalUtil.precise(quantity, exchangeInfoSymbolObject.getBaseAssetPrecision());
            binanceDirectApiService.marginTransferCoin(coin, adjustedQuantity, MarginTransferType.FROM_MAIN_TO_MARGIN);
            if (withChangeStatus) {
                updateBinanceExchangeStatus(position, BinanceExchangeStatus.TRANSFER_TO_MARGIN_DONE);
            }
        } catch (Exception e) {
            log.error("Exception during transfer to margin", e);
            if (withChangeStatus) {
                updateBinanceExchangeStatus(position, BinanceExchangeStatus.TRANSFER_TO_MARGIN_FAILED);
            } else {
                throw e;
            }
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

    public void transferFromMargin(SwapPosition position, Instrument instrument, double quantity,
                                   boolean isQuoteAsset, boolean withChangeStatus) {
        try {
            ExchangeInfoSymbolObject exchangeInfoSymbolObject = binanceInstrumentsInfoService.getExchangeInfoSymbolObject(instrument.getPair());
            String coin;
            double adjustedQuantity;
            if (isQuoteAsset) {
                coin = instrument.getQuoteCurrency();
                adjustedQuantity = DecimalUtil.precise(quantity, exchangeInfoSymbolObject.getQuoteAssetPrecision());
            } else {
                coin = instrument.getBaseCurrency();
                adjustedQuantity = DecimalUtil.precise(quantity, exchangeInfoSymbolObject.getBaseAssetPrecision());
            }
            log.info("Transfer from margin {} {}", coin, adjustedQuantity);
            binanceDirectApiService.marginTransferCoin(coin, adjustedQuantity, MarginTransferType.FROM_MARGIN_TO_MAIN);
            if (withChangeStatus) {
                updateBinanceExchangeStatus(position, BinanceExchangeStatus.TRANSFER_FROM_MARGIN_DONE);
            }
        } catch (Exception e) {
            log.error("Exception during transfer from margin", e);
            if (withChangeStatus) {
                updateBinanceExchangeStatus(position, BinanceExchangeStatus.TRANSFER_FROM_MARGIN_FAILED);
            } else {
                throw e;
            }
        }
    }

    protected void updateBinanceExchangeStatus(SwapPosition swapPosition, BinanceExchangeStatus binanceExchangeStatus) {
        swapPositionRepository.updateBinanceExchangeStatus(swapPosition, binanceExchangeStatus);
    }

    protected void setStatusAndSave(SwapTransaction swapTransaction, TransactionStatus status) {
        swapTransaction.setStatus(status);
        swapTransactionRepository.save(swapTransaction);
    }

    protected double calculateExchangeCommissionsUsd(OrderResponse marginOrderResponse) {
        double totalUsdCommissions = 0;
        for (OrderFill orderFill : marginOrderResponse.getFills()) {
            totalUsdCommissions += orderFill.getCommission() * quoteCurrencyHelper.getQuoteCurrencyPrice(orderFill.getCommissionAsset());
        }
        return totalUsdCommissions;
    }
}
