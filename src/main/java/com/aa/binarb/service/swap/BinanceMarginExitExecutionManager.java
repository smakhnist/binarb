package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.binance.BinanceDepositService;
import com.aa.binarb.service.binance.BinanceWithdrawalService;
import com.aa.binarb.service.binance.dto.CrossMarginDataObject;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.ThreadUtil;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.dexrt.api.MultiDexResponseOffers;
import com.aa.ira.notifier.TelegramSender;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import javax.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.stream.Collectors;

@Service
@Conditional(StrategyType.BINANCE_MARGIN_EXIT_CONDITION.class)
@Slf4j
public class BinanceMarginExitExecutionManager extends AbstractBinanceExitExecutionManager {

    private final BinanceMarginOrdersManager binanceMarginOrdersManager;
    private ThreadPoolExecutor pureExecutionPool;

    public BinanceMarginExitExecutionManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository, BlockchainSwapService blockchainSwapService, QuoteCurrencyHelper quoteCurrencyHelper,
                                             HealthMonitor healthMonitor, DexRTMultidexService dexRTMultidexService, AuditService auditService, DexRTService dexRTService, BinanceExchangeManager binanceExchangeManager, InstrumentService instrumentService, BinanceMarginOrdersManager binanceMarginOrdersManager) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, auditService, dexRTService);
        this.binanceMarginOrdersManager = binanceMarginOrdersManager;
    }

    @PostConstruct
    private void postConstruct() {
        this.pureExecutionPool = ThreadUtil.newFixedThreadPoolExposed(THREAD_POOL_SIZE);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return position.getPositionStatus() == PositionStatus.BINANCE_LOAN_DONE;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {
        return super.openPosition(instrument, entryPriceRecord, checkEntryPositionResponse, StrategyType.BINANCE_MARGIN_EXIT, new BinanceMarginExitPositionStatusChangeListener());
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        if (position.getPositionStatus() != PositionStatus.BINANCE_LOAN_DONE) {
            throw new IllegalStateException("You're trying to close position for which did not complete the loan");
        }
        position.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_INIT);
        swapPositionRepository.save(position);

        pureExecutionPool.execute(new Runnable() {
            @Override
            public void run() {
                binanceMarginOrdersManager.fireBinanceMarginExitTransaction(position, instrument);
                swapPositionRepository.save(position);
            }
        });
    }

    private static class BinanceMarginExitPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 5407613927128154587L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            PositionStatus positionStatus = swapPosition.getPositionStatus();
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            if (positionStatus == PositionStatus.SWAP_PERFORMED) {
                log.info("Swap done, start loan");
                swapPosition.setPositionStatus(PositionStatus.BINANCE_LOAN_INIT);
                swapPositionRepository.save(swapPosition);

                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());

                BinanceMarginOrdersManager binanceMarginOrdersManager = ApplicationContextProvider.get().getBean(BinanceMarginOrdersManager.class);

                SwapTransaction swapTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                binanceMarginOrdersManager.loanCoin(swapPosition, instrument, swapTransaction.getActualAmountOut());

                swapPositionRepository.save(swapPosition);

            } else if (positionStatus == PositionStatus.BINANCE_EXCHANGE_DONE) {
                // deposit
                log.info("Exchange done, start deposit");
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPosition.setPositionStatus(PositionStatus.BINANCE_DEPOSIT_INIT);
                swapPositionRepository.save(swapPosition);

                double transferAmount = entryTransaction.getActualAmountOut();

                BinanceDepositService binanceDepositService = ApplicationContextProvider.get().getBean(BinanceDepositService.class);
                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instr = instrumentService.getById(swapPosition.getInstrumentId());

                SwapTransaction binanceTransferTransaction = binanceDepositService.deposit(swapPosition, instr, transferAmount);

                swapPosition.setBinanceDepositTransactionId(binanceTransferTransaction.getId());
                // fee
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPosition.setTotalExitFeeUsd(PositionPnlCalculatorUtil.calculateBinanceCexFeeUsd(swapPosition, 0.075));
                swapPositionRepository.save(swapPosition);

                swapPositionRepository.save(swapPosition);
            }
            else if (positionStatus == PositionStatus.BINANCE_DEPOSIT_DONE) {
                log.info("Deposit done, start transfer to margin");

                swapPosition.setPositionStatus(PositionStatus.BINANCE_TRANSFER_TO_MARGIN_INIT);
                swapPositionRepository.save(swapPosition);

                SwapTransaction swapTransaction = swapTransactionRepository.getById(swapPosition.getBinanceDepositTransactionId());
                BinanceMarginOrdersManager binanceMarginOrdersManager = ApplicationContextProvider.get().getBean(BinanceMarginOrdersManager.class);

                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());

                binanceMarginOrdersManager.transferToMargin(swapPosition, instrument, swapTransaction.getRequestedAmountIn());

                swapPositionRepository.save(swapPosition);

            }
            else if (positionStatus == PositionStatus.BINANCE_TRANSFER_TO_MARGIN_DONE) {
                log.info("Transfer to margin done, start repay");
                SwapTransaction binanceDepositTransaction = swapTransactionRepository.getById(swapPosition.getBinanceDepositTransactionId());
                swapPosition.setTotalEntryFeeUsd(swapPosition.getTotalEntryFeeUsd() + binanceDepositTransaction.getSwapCoreInfo().getFeeUsd());

                // start repay
                swapPosition.setPositionStatus(PositionStatus.BINANCE_REPAY_INIT);
                swapPositionRepository.save(swapPosition);

                SwapTransaction swapTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                BinanceMarginOrdersManager binanceMarginOrdersManager = ApplicationContextProvider.get().getBean(BinanceMarginOrdersManager.class);

                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());

                binanceMarginOrdersManager.repayCoin(swapPosition, instrument, swapTransaction.getActualAmountOut(), false);

                swapPositionRepository.save(swapPosition);
            }
            else if (positionStatus == PositionStatus.BINANCE_REPAY_DONE) {
                log.info("Repay done, start transfer from margin");
                swapPosition.setPositionStatus(PositionStatus.BINANCE_TRANSFER_FROM_MARGIN_INIT);
                swapPositionRepository.save(swapPosition);

                BinanceInstrumentsInfoService binanceInstrumentsInfoService = ApplicationContextProvider.get().getBean(BinanceInstrumentsInfoService.class);
                String coin = InstrumentUtil.getBaseCurrency(swapPosition.getInstrument());
                CrossMarginDataObject crossMarginDataObject = binanceInstrumentsInfoService.getMarginCoinInfo(coin);

                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                double loanFee = entryTransaction.getActualAmountOut() * crossMarginDataObject.getDailyInterest() / 24;
                Double baseCurrencyPriceForPair = PositionPnlCalculatorUtil.getBaseCurrencyPriceForPair(swapPosition.getInstrument());
                double loanFeeUsd = baseCurrencyPriceForPair != null ? loanFee * baseCurrencyPriceForPair : 0;
                swapPosition.setTotalExitFeeUsd(swapPosition.getTotalExitFeeUsd() + loanFeeUsd);

                SwapTransaction swapTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
                BinanceMarginOrdersManager binanceMarginOrdersManager = ApplicationContextProvider.get().getBean(BinanceMarginOrdersManager.class);

                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());

                binanceMarginOrdersManager.transferFromMargin(swapPosition, instrument, swapTransaction.getActualAmountOut());

                swapPositionRepository.save(swapPosition);
            }

            else if (positionStatus == PositionStatus.BINANCE_TRANSFER_FROM_MARGIN_DONE) {
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPositionRepository.save(swapPosition);

                submitWithdrawalRequest(swapPosition, swapPositionRepository);
            }
            else if (positionStatus == PositionStatus.BINANCE_WITHDRAW_DONE) {
                log.info("Withdraw done");
                Double quoteCurrencyPriceForPair = PositionPnlCalculatorUtil.getQuoteCurrencyPriceForPair(swapPosition.getInstrument());
                SwapTransaction withdrawTransaction = swapTransactionRepository.getById(swapPosition.getBinanceWithdrawTransactionId());
                double withdrawalFee = quoteCurrencyPriceForPair != null ? withdrawTransaction.getBinanceWithdrawHistoryObject().getTransactionFee() * quoteCurrencyPriceForPair : 0.0;
                swapPosition.setTotalExitFeeUsd(swapPosition.getTotalExitFeeUsd() + withdrawalFee);

                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
                sendTG(String.format("Withdraw complete for %s", swapPosition.getInstrument()));
            }
        }

        private void sendTG(String message) {
            String telegramChannel = ApplicationContextProvider.get().getEnvironment().getProperty("binarb.telegram.receiver.channel");
            if (StringUtils.isNotEmpty(telegramChannel)) {
                TelegramSender telegramSender = ApplicationContextProvider.get().getBean(TelegramSender.class);
                telegramSender.sendMessageAsync(telegramChannel, message);
            } else {
                log.warn("Telegram channel for notifications isn't defined");
            }
        }

        private void submitWithdrawalRequest(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
            BinanceWithdrawalService binanceWithdrawalService = ApplicationContextProvider.get().getBean(BinanceWithdrawalService.class);
            double amountOut = exitTransaction.getActualAmountOut();
            String quoteCurrency = InstrumentUtil.getQuoteCurrency(swapPosition.getInstrument());

            swapPosition.setPositionStatus(PositionStatus.BINANCE_WITHDRAW_INIT);
            swapPositionRepository.save(swapPosition);

            try {
                log.info("Binance withdrawal for {} of size {} is about to submit", quoteCurrency, amountOut);
                String withdrawId = UUID.randomUUID().toString();
                SwapTransaction swapTransaction = binanceWithdrawalService.withdraw(swapPosition, withdrawId, quoteCurrency, amountOut, new ChangePositionStatusTransactionHandler(PositionStatus.BINANCE_WITHDRAW_DONE, PositionStatus.BINANCE_WITHDRAW_FAILED));
                swapTransactionRepository.save(swapTransaction);
                swapPosition.setBinanceWithdrawTransactionId(swapTransaction.getId());
                swapPositionRepository.save(swapPosition);
                log.info("Binance withdrawalInitId {} for {} of size {} has been submitted", withdrawId, quoteCurrency, amountOut);
            } catch (Exception e) {
                log.error("Error in Binance withdrawal call for {}", quoteCurrency, e);
                swapPosition.setPositionStatus(PositionStatus.BINANCE_WITHDRAW_FAILED);
                swapPositionRepository.save(swapPosition);
                sendTG(String.format("Withdrawal failed for %s", swapPosition.getInstrument()));
            }
        }
    }
}
