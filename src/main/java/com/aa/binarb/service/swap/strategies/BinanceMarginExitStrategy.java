package com.aa.binarb.service.swap.strategies;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.binance.BinanceDepositService;
import com.aa.binarb.service.binance.dto.CrossMarginDataObject;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.GasEstimator;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.instruments.BinanceInstrumentsInfoService;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.service.instruments.instrumentsFilter.BinanceMarginExitInstrumentsFilter;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.BinanceMarginOrdersManager;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.PositionPnlCalculatorUtil;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.util.DecimalUtil;
import com.aa.binarb.util.StopWatch2;
import com.aa.binarb.util.ThreadUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;

@Service
@Slf4j
public class BinanceMarginExitStrategy extends AbstractBinanceExitStrategy {

    private final BinanceMarginOrdersManager binanceMarginOrdersManager;

    private ThreadPoolExecutor binanceSwapExecutor;

    private ThreadPoolExecutor dexSwapExecutor;

    private final QuoteCurrencyHelper quoteCurrencyHelper;

    public BinanceMarginExitStrategy(SwapPositionRepository swapPositionRepository,
                                     SwapTransactionRepository swapTransactionRepository,
                                     BlockchainSwapService blockchainSwapService,
                                     QuoteCurrencyHelper quoteCurrencyHelper,
                                     HealthMonitor healthMonitor,
                                     DexRTMultidexService dexRTMultidexService,
                                     BinanceMarginExitInstrumentsFilter binanceMarginExitInstrumentsFilter,
                                     AuditService auditService,
                                     BinanceMarginOrdersManager binanceMarginOrdersManager,
                                     GasEstimator gasEstimator) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, binanceMarginExitInstrumentsFilter, auditService, gasEstimator, StrategyType.BINANCE_MARGIN_EXIT);
        this.binanceMarginOrdersManager = binanceMarginOrdersManager;
        this.binanceSwapExecutor = ThreadUtil.newSingleThreadExecutorExposed();
        this.dexSwapExecutor = ThreadUtil.newSingleThreadExecutorExposed();
        this.quoteCurrencyHelper = quoteCurrencyHelper;
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return false;
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        // check is current amount is loanable
        CheckEntryPositionResponse checkEntryPositionResponse = super.checkEntryPosition(priceRecord, instrument);
        if (checkEntryPositionResponse.isResponse()) {
            double tradesizeMultiplier = TRADESIZE_MULTIPLIER != null ? TRADESIZE_MULTIPLIER : 1;
            double tradeSize = checkEntryPositionResponse.getBestDexEntryLevel().getAmount() * tradesizeMultiplier;
            tradeSize = Math.min(TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue(), tradeSize);
            double minAmountOut = calculateMinAmountOut(tradeSize, checkEntryPositionResponse.getBestDexEntryLevel().getPrice(), true, MIN_ENTRY_SLIPPAGE_PERCENT);
            if (!binanceMarginOrdersManager.isLoanableAmount(instrument, minAmountOut)) {
                checkEntryPositionResponse.setResponse(false);
            }
        }
        return checkEntryPositionResponse;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord,
                                     CheckEntryPositionResponse checkEntryPositionResponse) {
        return binanceAndDexEntry(instrument, entryPriceRecord, checkEntryPositionResponse);
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
    }

    private SwapPosition binanceAndDexEntry(Instrument instrument, PriceRecord entryPriceRecord,
                                                  CheckEntryPositionResponse checkEntryPositionResponse) {
        String coinFrom = instrument.getQuoteCurrency();
        Double sizeMultiplier = checkEntryPositionResponse.getMultiplier();
        double tradesizeMultiplier = TRADESIZE_MULTIPLIER != null ? TRADESIZE_MULTIPLIER : 1;
        double maxTradeSize = checkEntryPositionResponse.getBestDexEntryLevel().getAmount() * tradesizeMultiplier;
        double tradeSize = Math.min(TRADESIZE.get(coinFrom).doubleValue(), maxTradeSize);
        String entryTokenId = ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(coinFrom);

        SwapPosition swapPosition = new SwapPosition();
        swapPosition.setCreatedDate(NtpDateProvider.getAsDate());
        swapPosition.setEntryPriceRecord(entryPriceRecord);
        swapPosition.setEntrySlippagePercent(checkEntryPositionResponse.getSlippage());
        swapPosition.setTokenFrom(entryTokenId);
        swapPosition.setTokenTo(instrument.getPrimaryDexTokenId());
        swapPosition.setInstrumentId(instrument.getId());
        swapPosition.setInstrument(instrument.getPair());
        swapPosition.setSize(tradeSize);
        swapPosition.setSetupMultiplier(sizeMultiplier);
        swapPosition.setStatusChangeListener(new BinanceMarginExitPositionStatusChangeListener());
        swapPosition.setPositionStatus(PositionStatus.SWAP_INITIALIZED);
        swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.EXCHANGE_INIT);
        swapPosition.setEntryDiffBetweenStraigtAndMultidex(checkEntryPositionResponse.getDiffBetweenStraigtAndMultidex());
        swapPosition.setEntryDexes(checkEntryPositionResponse.getEntryDexes());
        swapPosition.setStrategyType(getStrategyType());
        swapPosition.setBenchmarkExchange(checkEntryPositionResponse.getBenchmarkExchange());

        double expectedGrossPnlPercent = checkEntryPositionResponse.getExpectedGrossPnlPercent();
        swapPosition.setEntryDiffPercent(expectedGrossPnlPercent);

        double inOutSpreadPercent = checkEntryPositionResponse.getInOutSpreadPercent();
        swapPosition.setEntryInOutSpreadPercent(inOutSpreadPercent);

        swapPosition.setMinDesiredProfitPercent(MIN_DESIRED_PROFIT_PERCENT);


        double projectedGrossPnlUsd = checkEntryPositionResponse.getProjectedGrossPnlUsd();
        swapPosition.setEntryProjectedGrossPnlUsd(projectedGrossPnlUsd);

        double askPriceEntryFloor = checkEntryPositionResponse.getBestDexEntryLevel().getPrice();

        // we set minimum slippage for margin exit strategy
        double minAmountOut = calculateMinAmountOut(tradeSize, askPriceEntryFloor, true, MIN_ENTRY_SLIPPAGE_PERCENT);
        StopWatch2 stopWatch = new StopWatch2();
        swapPositionRepository.save(swapPosition);
        log.info("Save SwapPosition {} millis", stopWatch.stop());

        double gasPrice = checkEntryPositionResponse.getGasPrice();


        double quantity = DecimalUtil.floor(minAmountOut, instrument.getBinanceExchangeStepSize());

        SwapTransaction binanceExitOrderTransaction = new SwapTransaction(quantity,null, TransactionType.BINANCE_CEX_EXECUTION,
                swapPosition.getInstrument());
        binanceExitOrderTransaction.setPositionId(swapPosition.getId());

        swapTransactionRepository.save(binanceExitOrderTransaction);

        swapPosition.setExitTransactionId(binanceExitOrderTransaction.getId());

        this.binanceSwapExecutor.submit(() -> {
            binanceMarginOrdersManager.binanceMarginSwap(swapPosition, binanceExitOrderTransaction, instrument, quantity);
        });

        Future<SwapTransaction> futureDex = this.dexSwapExecutor.submit(() -> blockchainSwapService.swap(swapPosition.getId(),
                entryTokenId,
                instrument.getPair(), tradeSize, minAmountOut, askPriceEntryFloor,
                checkEntryPositionResponse.getBestDexEntryLevel(), gasPrice, TransactionType.ENTRY,
                new ChangePositionStatusTransactionHandler(PositionStatus.SWAP_PERFORMED, PositionStatus.SWAP_ERROR)));

        try {
            SwapTransaction entryTransaction = futureDex.get();
            swapPosition.setEntryTransactionId(entryTransaction.getId());
            swapPositionRepository.save(swapPosition);
        } catch (Exception e) {
            throw new RuntimeException("Error while executing swap", e);
        }

        return swapPosition;
    }

    private static class BinanceMarginExitPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 5407613927128154587L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            PositionStatus positionStatus = swapPosition.getPositionStatus();
            BinanceExchangeStatus binanceExchangeStatus = swapPosition.getBinanceExchangeStatus();
            SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
            log.info(String.format("Update status. Position status:%s, Binance exchange status:%s", positionStatus, binanceExchangeStatus));
            if (positionStatus == PositionStatus.SWAP_PERFORMED && binanceExchangeStatus == BinanceExchangeStatus.EXCHANGE_DONE) {
                // deposit
                log.info("Exchange done, start deposit");
                SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
                swapPosition.setTotalEntryFeeUsd(entryTransaction.getSwapCoreInfo().getFeeUsd());
                swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.DEPOSIT_INIT);
                swapPositionRepository.save(swapPosition);

                double transferAmount = entryTransaction.getActualAmountOut();

                BinanceDepositService binanceDepositService = ApplicationContextProvider.get().getBean(BinanceDepositService.class);
                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instr = instrumentService.getById(swapPosition.getInstrumentId());

                SwapTransaction binanceTransferTransaction = binanceDepositService.deposit(swapPosition, instr, transferAmount);

                swapPosition.setBinanceDepositTransactionId(binanceTransferTransaction.getId());

                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPosition.setTotalExitFeeUsd(exitTransaction.getSwapCoreInfo().getFeeUsd());
                swapPositionRepository.save(swapPosition);
            }
            else if (positionStatus == PositionStatus.SWAP_ERROR && binanceExchangeStatus == BinanceExchangeStatus.EXCHANGE_DONE) {
                // filed exchange on dex, success on binance
                log.info("Dex swap error, binance exchange done. Return position back on binance");

                SwapTransaction binanceExitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());

                swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.REVERSE_POSITION_INIT);
                BinanceMarginOrdersManager binanceMarginOrdersManager = ApplicationContextProvider.get().getBean(BinanceMarginOrdersManager.class);
                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());
                binanceMarginOrdersManager.binanceMarginRevertPosition(swapPosition, binanceExitTransaction, instrument);
            }
            else if (positionStatus == PositionStatus.SWAP_PERFORMED && binanceExchangeStatus == BinanceExchangeStatus.EXCHANGE_FAILED) {
                // success exchange on dex, failed on binance
                log.info("Exchange failed on binance and success on dex");

            } else if (positionStatus == PositionStatus.SWAP_INITIALIZED && binanceExchangeStatus == BinanceExchangeStatus.EXCHANGE_DONE) {
                // There may be irrelevant statuses here, because statuses are updated simultaneously in different places.
                // Reload position first
                swapPosition = swapPositionRepository.getById(swapPosition.getId());
                if (swapPosition.getPositionStatus() != PositionStatus.SWAP_INITIALIZED) {
                    swapPosition.setPositionStatus(swapPosition.getPositionStatus());
                }
            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.DEPOSIT_DONE) {
                log.info("Deposit done, start transfer to margin");

                swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.TRANSFER_TO_MARGIN_INIT);
                swapPositionRepository.save(swapPosition);

                SwapTransaction swapTransaction = swapTransactionRepository.getById(swapPosition.getBinanceDepositTransactionId());
                BinanceMarginOrdersManager binanceMarginOrdersManager = ApplicationContextProvider.get().getBean(BinanceMarginOrdersManager.class);

                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());

                binanceMarginOrdersManager.transferToMargin(swapPosition, instrument, swapTransaction.getRequestedAmountIn(), true);

                swapPositionRepository.save(swapPosition);

            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.TRANSFER_TO_MARGIN_DONE) {
                log.info("Transfer to margin done, start repay");
                SwapTransaction binanceDepositTransaction = swapTransactionRepository.getById(swapPosition.getBinanceDepositTransactionId());
                swapPosition.setTotalEntryFeeUsd(swapPosition.getTotalEntryFeeUsd() + binanceDepositTransaction.getSwapCoreInfo().getFeeUsd());

                // start repay
                swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.REPAY_INIT);
                swapPositionRepository.save(swapPosition);

                SwapTransaction swapTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());
                BinanceMarginOrdersManager binanceMarginOrdersManager = ApplicationContextProvider.get().getBean(BinanceMarginOrdersManager.class);

                InstrumentService instrumentService = ApplicationContextProvider.get().getBean(InstrumentService.class);
                Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());

                binanceMarginOrdersManager.repayCoin(swapPosition, instrument, swapTransaction.getActualAmountOut(), true);

                swapPositionRepository.save(swapPosition);
            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.REPAY_DONE) {
                log.info("Repay done, start transfer from margin");
                swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.TRANSFER_FROM_MARGIN_INIT);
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

                binanceMarginOrdersManager.transferFromMargin(swapPosition, instrument, swapTransaction.getActualAmountOut(), true, true);

                swapPositionRepository.save(swapPosition);
            }

            else if (binanceExchangeStatus == BinanceExchangeStatus.TRANSFER_FROM_MARGIN_DONE) {
                PositionPnlCalculatorUtil.calculateAndSetPnlAndPnlUsd(swapPosition);
                swapPositionRepository.save(swapPosition);

                submitWithdrawalRequest(swapPosition, swapPositionRepository);
            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.WITHDRAW_DONE && positionStatus != PositionStatus.FINISHED) {
                handleWithdraw(swapPosition, swapPositionRepository, swapTransactionRepository);
            }
            else if (binanceExchangeStatus == BinanceExchangeStatus.DEPOSIT_BNB_DONE && positionStatus != PositionStatus.FINISHED) {
                handleDepositBnbToContract(swapPosition, swapPositionRepository, swapTransactionRepository);
            }
        }
    }
}
