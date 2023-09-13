package com.aa.binarb.service.swap.strategies;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Exchange;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentUtil;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangeBinanceExchangeStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.binance.BinanceWithdrawalService;
import com.aa.binarb.service.blockchain.BlockchainDexService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.GasEstimator;
import com.aa.binarb.service.blockchain.dto.DepositContractResponse;
import com.aa.binarb.service.instruments.instrumentsFilter.InstrumentsFilter;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.PositionPnlCalculatorUtil;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.service.swap.TargetProfitSpreadResponse;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.dexrt.api.MultiDexResponseOffers;
import com.aa.ira.notifier.TelegramSender;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;


@Slf4j
public abstract class AbstractBinanceExitStrategy extends AbstractBinarbStrategy {
    @Value("${binarb.exchange.thread.pool.size}")
    protected int THREAD_POOL_SIZE;
    @ReloadableValue("${binarb.transactions.swap.gas.price}")
    protected Double SWAP_GAS_PRICE;
    @ReloadableValue("${binarb.transactions.swap.gas.based.on.estimated.pnl.percent}")
    protected Double SWAP_GAS_PRICE_PERCENT;

    protected GasEstimator gasEstimator;


    @ReloadableValue("${binarb.trading.use.multidex.after.profit.percent}")
    protected double MULTIDEX_AFTER_PROFIT_PERCENT;

    public AbstractBinanceExitStrategy(SwapPositionRepository swapPositionRepository,
                                       SwapTransactionRepository swapTransactionRepository,
                                       BlockchainSwapService blockchainSwapService,
                                       QuoteCurrencyHelper quoteCurrencyHelper,
                                       HealthMonitor healthMonitor,
                                       DexRTMultidexService dexRTMultidexService,
                                       InstrumentsFilter instrumentsFilter,
                                       AuditService auditService,
                                       DexRTService dexRTService,
                                       GasEstimator gasEstimator,
                                       StrategyType strategyType) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, instrumentsFilter, auditService, dexRTService, strategyType);
        this.gasEstimator = gasEstimator;
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        // todo we need more elegant way to avoid XXXBNB pairs for contract swap
        if (instrument.getQuoteCurrency().equals("BNB")) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }
        PriceQuote benchmarkQuote = !CollectionUtils.isEmpty(priceRecord.getBenchmarkQuotes()) ? priceRecord.getBenchmarkQuotes().get(Exchange.BINANCE) : null;

        if (priceRecord.getPrimaryDexOfferRT() == null ||
                CollectionUtils.isEmpty(priceRecord.getPrimaryDexOfferRT().getAskLevels()) ||
                benchmarkQuote == null) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        DexOfferRT dexOfferRT = priceRecord.getPrimaryDexOfferRT();
        TargetProfitSpreadResponse targetProfit = getTargetProfitSpread(dexOfferRT.getAskLevels(), benchmarkQuote, instrument, false, null);

        if (targetProfit == null) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        if (targetProfit.getBestMultiplier() == CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL) {
            return CheckEntryPositionResponse.noEntry(targetProfit.getTargetProfitPercent());
        }

        // check whether potential profit is bigger than MIN_DESIRED_PROFIT_PERCENT
        if (targetProfit.getTargetProfitPercent() >= MIN_DESIRED_PROFIT_PERCENT + MIN_ENTRY_SLIPPAGE_PERCENT) {
            log.info("targetProfitPercent={} for {}. Initiating an entry trade", targetProfit.getTargetProfitPercent(), instrument.getPair());

            // check expected return in USD
            if (MIN_DESIRED_USD_PNL != null) {
                if (targetProfit.getBestLevelUsdPnL() < MIN_DESIRED_USD_PNL) {
                    log.info("expectedUsdPnl for {} is {}. Skip entry", instrument.getPair(), targetProfit.getBestLevelUsdPnL());
                    return CheckEntryPositionResponse.noEntry(targetProfit.getTargetProfitPercent());
                }
            }

            double multiplier = targetProfit.getBestLevel().getAmount() / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();

            double gasPrice;
            if (SWAP_GAS_PRICE_PERCENT != null && SWAP_GAS_PRICE_PERCENT > 0.0) {
                double gasUsd = targetProfit.getBestLevelUsdPnL() * SWAP_GAS_PRICE_PERCENT;
                gasPrice = gasEstimator.estimateGasGwei(targetProfit.bestLevel.getPath(), gasUsd);
                log.info(String.format("Estimated pnl: %.2f, estimated gas price gwei:%.2f", targetProfit.getBestLevelUsdPnL(), gasPrice));
                // for small amounts
                gasPrice = Math.max(gasPrice, 3);
            } else {
                gasPrice = SWAP_GAS_PRICE;
            }

            return CheckEntryPositionResponse.builder()
                    .response(true)
                    .projectedGrossPnlUsd(targetProfit.getBestLevelUsdPnL())
                    .bestDexEntryLevel(targetProfit.getBestLevel())
                    .expectedGrossPnlPercent(targetProfit.getTargetProfitPercent())
                    .inOutSpreadPercent(targetProfit.getInOutSpreadPercent())
                    .entryDexes(targetProfit.getEntryDexes())
                    .multiplier(multiplier)
                    .benchmarkExchange(Exchange.BINANCE)
                    .multidex(targetProfit.isMultidex())
                    .gasPrice(gasPrice)
                    .slippage(targetProfit.getTargetProfitPercent() - MIN_DESIRED_PROFIT_PERCENT)
                    .diffBetweenStraigtAndMultidex(targetProfit.getDiffBetweenStraightAndMultidex())
                    .build();
        } else {
            return CheckEntryPositionResponse.noEntry(targetProfit.getTargetProfitPercent());
        }
    }

    protected TargetProfitSpreadResponse getTargetProfitSpread(Map<Double, DexOfferLevel> offerLevels,
                                                             PriceQuote benchmarkQuote, Instrument instrument,
                                                             boolean multidex, Double straightTargetProfitPercent) {
        DexOfferLevel bestLevel = null;
        double bestLevelPnl = -Double.MAX_VALUE; // yes, not Double.MIN_VALUE
        double bestMultiplier = 0;
        for (Map.Entry<Double, DexOfferLevel> entryLevel : offerLevels.entrySet()){
            DexOfferLevel level = entryLevel.getValue();
            double val = level.getAmount() * (benchmarkQuote.getBid() - level.getPrice());
            if (val > bestLevelPnl){
                bestLevelPnl = val;
                bestLevel = level;
                bestMultiplier = bestLevel.getAmount() / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
            }
        }

        if (bestLevel != null) {
            double targetProfitPercent = 100.0 * (benchmarkQuote.getBid() - bestLevel.getPrice()) / benchmarkQuote.getBid();
            double bestLevelUsdPnl = bestLevel.getAmount() * getQuoteCurrencyPriceUsd(instrument) * targetProfitPercent / 100.0;
            Double diffBetweenStraightAndMultidex = straightTargetProfitPercent != null ? targetProfitPercent - straightTargetProfitPercent : null;

            List<String> dexes = null;
            dexes = bestLevel.getPath().stream().map(dexPathItem -> dexPathItem.getDexPair().getDex().name()).collect(Collectors.toList());

            return new TargetProfitSpreadResponse(targetProfitPercent, 0.0, bestLevel, bestMultiplier, bestLevelUsdPnl, multidex, diffBetweenStraightAndMultidex, dexes);
        }
        return null;
    }

    @Override
    public abstract boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord);

    @Override
    public abstract SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, CheckEntryPositionResponse checkEntryPositionResponse);

    @Override
    public abstract void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument);

    protected static void submitWithdrawalRequest(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
        SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
        SwapTransaction exitTransaction = swapTransactionRepository.getById(swapPosition.getExitTransactionId());
        BinanceWithdrawalService binanceWithdrawalService = ApplicationContextProvider.get().getBean(BinanceWithdrawalService.class);
        double amountOut = exitTransaction.getActualAmountOut();
        String quoteCurrency = InstrumentUtil.getQuoteCurrency(swapPosition.getInstrument());

        swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.WITHDRAW_INIT);
        swapPositionRepository.save(swapPosition);

        try {
            log.info("Binance withdrawal for {} of size {} is about to submit", quoteCurrency, amountOut);
            String withdrawId = UUID.randomUUID().toString();
            SwapTransaction swapTransaction = binanceWithdrawalService.withdraw(swapPosition, withdrawId, quoteCurrency, amountOut, new ChangeBinanceExchangeStatusTransactionHandler(BinanceExchangeStatus.WITHDRAW_DONE, BinanceExchangeStatus.WITHDRAW_FAILED));
            swapTransactionRepository.save(swapTransaction);
            swapPosition.setBinanceWithdrawTransactionId(swapTransaction.getId());
            swapPositionRepository.save(swapPosition);
            log.info("Binance withdrawalInitId {} for {} of size {} has been submitted", withdrawId, quoteCurrency, amountOut);
        } catch (Exception e) {
            log.error("Error in Binance withdrawal call for {}", quoteCurrency, e);
            swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.WITHDRAW_FAILED);
            swapPositionRepository.save(swapPosition);
            sendTG(String.format("Withdrawal failed for %s", swapPosition.getInstrument()));
        }
    }

    protected static void handleWithdraw(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository) {
        Double quoteCurrencyPriceForPair = PositionPnlCalculatorUtil.getQuoteCurrencyPriceForPair(swapPosition.getInstrument());
        SwapTransaction withdrawTransaction = swapTransactionRepository.getById(swapPosition.getBinanceWithdrawTransactionId());
        double withdrawalFee = quoteCurrencyPriceForPair != null ? withdrawTransaction.getBinanceWithdrawHistoryObject().getTransactionFee() * quoteCurrencyPriceForPair : 0.0;
        swapPosition.setTotalExitFeeUsd(swapPosition.getTotalExitFeeUsd() + withdrawalFee);


        if (withdrawTransaction.getTransactionType() == TransactionType.BINANCE_BNB_WITHDRAW) {
            swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.DEPOSIT_BNB_INIT);
            swapPositionRepository.save(swapPosition);
            depositBnbToContract(swapPosition, swapPositionRepository);

        } else {
            swapPosition.setPositionStatus(PositionStatus.FINISHED);
            swapPositionRepository.save(swapPosition);
        }
        sendTG(String.format("Withdraw complete for %s", swapPosition.getInstrument()));
    }

    protected static void handleDepositBnbToContract(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository) {
        SwapTransaction depositContractTransaction = swapTransactionRepository.getById(swapPosition.getDepositContractTransactionId());
        swapPosition.setTotalEntryFeeUsd(swapPosition.getTotalEntryFeeUsd() + depositContractTransaction.getSwapCoreInfo().getFeeUsd());
        swapPositionRepository.save(swapPosition);
        swapPosition.setPositionStatus(PositionStatus.FINISHED);
        swapPositionRepository.save(swapPosition);
        sendTG(String.format("Deposit to contract complete for %s", swapPosition.getInstrument()));
    }

    protected static void depositBnbToContract(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
        SwapTransactionRepository swapTransactionRepository = ApplicationContextProvider.get().getBean(SwapTransactionRepository.class);
        SwapTransaction withdrawTransaction = swapTransactionRepository.getById(swapPosition.getBinanceWithdrawTransactionId());
        double amount = withdrawTransaction.getActualAmountOut();
        BlockchainDexService blockchainDexService = ApplicationContextProvider.get().getBean(BlockchainDexService.class);

        SwapTransaction swapTransaction = new SwapTransaction(amount, amount, TransactionType.DEPOSIT_CONTRACT, withdrawTransaction.getInstrumentName());
        swapTransaction.setPositionId(swapPosition.getId());

        swapTransaction.setTransactionFinishedHandler(new ChangeBinanceExchangeStatusTransactionHandler(BinanceExchangeStatus.DEPOSIT_BNB_DONE, BinanceExchangeStatus.DEPOSIT_BNB_FAILED));

        DepositContractResponse depositContractResponse = blockchainDexService.depositContract(amount);
        swapTransaction.setInitiateDepositContractResponse(depositContractResponse);

        swapTransactionRepository.save(swapTransaction);

        swapPosition.setDepositContractTransactionId(swapTransaction.getId());

    }


    protected static void sendTG(String message) {
        String telegramChannel = ApplicationContextProvider.get().getEnvironment().getProperty("binarb.telegram.receiver.channel");
        if (StringUtils.isNotEmpty(telegramChannel)) {
            TelegramSender telegramSender = ApplicationContextProvider.get().getBean(TelegramSender.class);
            telegramSender.sendMessageAsync(telegramChannel, message);
        } else {
            log.warn("Telegram channel for notifications isn't defined");
        }
    }
}
