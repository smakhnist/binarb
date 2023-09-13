package com.aa.binarb.service.swap.strategies;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Exchange;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.blockchain.GasEstimator;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.instruments.instrumentsFilter.BinanceMarginExitInstrumentsFilter;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.service.swap.TargetProfitSpreadResponse;
import com.aa.binarb.util.StopWatch2;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import java.util.Map;

@Slf4j
@Service
public class BlockingMarginExitStrategy extends AbstractBinanceExitStrategy{

    public BlockingMarginExitStrategy(SwapPositionRepository swapPositionRepository,
                                     SwapTransactionRepository swapTransactionRepository,
                                     BlockchainSwapService blockchainSwapService,
                                     QuoteCurrencyHelper quoteCurrencyHelper,
                                     HealthMonitor healthMonitor,
                                     DexRTMultidexService dexRTMultidexService,
                                     BinanceMarginExitInstrumentsFilter binanceMarginExitInstrumentsFilter,
                                     AuditService auditService,
                                     DexRTService dexRTService,
                                     GasEstimator gasEstimator) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, binanceMarginExitInstrumentsFilter, auditService, dexRTService, gasEstimator, StrategyType.BLOCKING_MARGIN_EXIT);
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        if (instrument.getQuoteCurrency().equals("BNB")) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        if (priceRecord.getPrimaryDexOfferRT() == null ||
                CollectionUtils.isEmpty(priceRecord.getPrimaryDexOfferRT().getAskLevels()) ||
                CollectionUtils.isEmpty(priceRecord.getBenchmarkQuotes())) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        DexOfferRT dexOfferRT = priceRecord.getPrimaryDexOfferRT();

        TargetProfitSpreadResponse bestTargetProfit = null;
        Exchange bestExchange = null;
        for (Map.Entry<Exchange, PriceQuote> entry : priceRecord.getBenchmarkQuotes().entrySet()) {
            PriceQuote benchmarkQuote = entry.getValue();
            Exchange exchange = entry.getKey();

            if (exchange == Exchange.BINANCE) {
                continue;
            }

            TargetProfitSpreadResponse targetProfit = getTargetProfitSpread(dexOfferRT.getAskLevels(), benchmarkQuote, instrument, false, null);
            if (targetProfit != null) {
                if (bestTargetProfit == null || targetProfit.getBestLevelUsdPnL() > bestTargetProfit.getBestLevelUsdPnL()) {
                    bestTargetProfit = targetProfit;
                    bestExchange = exchange;
                }
            }
        }

        if (bestTargetProfit == null) {
            return CheckEntryPositionResponse.noEntry(0.0);
        }

        if (bestTargetProfit.getBestMultiplier() == CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL) {
            return CheckEntryPositionResponse.noEntry(bestTargetProfit.getTargetProfitPercent());
        }

        // check whether potential profit is bigger than MIN_DESIRED_PROFIT_PERCENT
        if (bestTargetProfit.getTargetProfitPercent() >= MIN_DESIRED_PROFIT_PERCENT + MIN_ENTRY_SLIPPAGE_PERCENT) {
            log.info("targetProfitPercent={} for {}. Initiating an entry trade", bestTargetProfit.getTargetProfitPercent(), instrument.getPair());

            // check expected return in USD
            if (MIN_DESIRED_USD_PNL != null) {
                if (bestTargetProfit.getBestLevelUsdPnL() < MIN_DESIRED_USD_PNL) {
                    log.info("expectedUsdPnl for {} is {}. Skip entry", instrument.getPair(), bestTargetProfit.getBestLevelUsdPnL());
                    return CheckEntryPositionResponse.noEntry(bestTargetProfit.getTargetProfitPercent());
                }
            }

            double multiplier = bestTargetProfit.getBestLevel().getAmount() / TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();

            double gasPrice = SWAP_GAS_PRICE;

            return CheckEntryPositionResponse.builder()
                    .response(true)
                    .projectedGrossPnlUsd(bestTargetProfit.getBestLevelUsdPnL() + 10)
                    .bestDexEntryLevel(bestTargetProfit.getBestLevel())
                    .expectedGrossPnlPercent(bestTargetProfit.getTargetProfitPercent())
                    .inOutSpreadPercent(bestTargetProfit.getInOutSpreadPercent())
                    .entryDexes(bestTargetProfit.getEntryDexes())
                    .multiplier(multiplier)
                    .benchmarkExchange(bestExchange)
                    .multidex(bestTargetProfit.isMultidex())
                    .gasPrice(gasPrice)
                    .slippage(bestTargetProfit.getTargetProfitPercent() - MIN_DESIRED_PROFIT_PERCENT)
                    .diffBetweenStraigtAndMultidex(bestTargetProfit.getDiffBetweenStraightAndMultidex())
                    .build();
        } else {
            return CheckEntryPositionResponse.noEntry(bestTargetProfit.getTargetProfitPercent());
        }
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber() > position.getEntryPriceRecord().getPrimaryDexOfferRT().getLatestChangeBlockNumber();
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, CheckEntryPositionResponse checkEntryPositionResponse) {
        String coinFrom = instrument.getQuoteCurrency();
        Double sizeMultiplier = checkEntryPositionResponse.getMultiplier();
        double tradesizeMultiplier = TRADESIZE_MULTIPLIER != null ? TRADESIZE_MULTIPLIER : 1;
        double tradeSize = checkEntryPositionResponse.getBestDexEntryLevel().getAmount() * tradesizeMultiplier;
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
        swapPosition.setPositionStatus(PositionStatus.SWAP_INITIALIZED);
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

        StopWatch2 stopWatch = new StopWatch2();
        swapPositionRepository.save(swapPosition);
        log.info("Save SwapPosition {} millis", stopWatch.stop());

        return swapPosition;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {
        position.setPositionStatus(PositionStatus.FINISHED);
        swapPositionRepository.save(position);
    }
}
