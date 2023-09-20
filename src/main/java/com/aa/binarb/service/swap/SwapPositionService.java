package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Exchange;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.swap.strategies.BinarbStrategy;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.dexrt.api.DexOfferLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class SwapPositionService {
    private final SwapPositionRepository swapPositionRepository;
    private final SwapTransactionRepository swapTransactionRepository;
    private final PriceRecordSupplier priceRecordSupplier;
    private final QuoteCurrencyHelper quoteCurrencyHelper;
    private final InstrumentService instrumentService;
    private final ApplicationContext context;

    public List<SwapPosition> getActivePositions() {
        List<SwapPosition> activePositions = swapPositionRepository.getActivePositions();

        List<String> activePositionIds = activePositions.stream().map(SwapPosition::getId).collect(Collectors.toList());
        List<SwapTransaction> swapTransactions = swapTransactionRepository.findByPositionIdIn(activePositionIds);
        Map<String, SwapTransaction> swapTransactionMap = swapTransactions.stream().collect(Collectors.toMap(SwapTransaction::getId, st -> st, (a, b) -> b));

        List<String> instrumentIds = activePositions.stream().map(SwapPosition::getInstrumentId).collect(Collectors.toList());
        List<Instrument> instruments = instrumentService.getByIds(instrumentIds);
        Map<String, Instrument> instrumentMap = instruments.stream().collect(Collectors.toMap(Instrument::getId, instrument -> instrument, (a, b) -> b));

        for (SwapPosition swapPosition : activePositions) {
            if (swapPosition.getEntryTransactionId() != null) {
                SwapTransaction entryTransaction = swapTransactionMap.get(swapPosition.getEntryTransactionId());
                if (entryTransaction.getStatus() == TransactionStatus.FINISHED) {
                    try {
                        Instrument instrument = instrumentMap.get(swapPosition.getInstrumentId());
                        PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument);
                        double pnl = getPnl(entryTransaction, swapPosition.getStrategyType(), swapPosition.getBenchmarkExchange(), priceRecord, swapPosition.getSize());
                        swapPosition.setPnl(pnl);
                        Double quoteCurrencyPrice = quoteCurrencyHelper.getQuoteCurrencyPrice(instrument.getQuoteCurrency());
                        if (quoteCurrencyPrice != null) {
                            swapPosition.setPnlUsd(pnl * quoteCurrencyPrice);
                        }
                    } catch (Exception e) {
                        log.error(String.format("Can not calculate pnl for swap position %s - %s",
                                swapPosition.getId(), swapPosition.getInstrument()), e);
                    }
                }
            }
        }
        return activePositions;
    }

    private double getPnl(SwapTransaction entryTransaction, StrategyType strategyType, Exchange benchmarkExchange, PriceRecord priceRecord, double positionSize) {
        PriceQuote benchmarkQuote = priceRecord.getBenchmarkQuotes().get(benchmarkExchange);
        switch (strategyType){
            case BINANCE_EXIT:
                return entryTransaction.getActualAmountOut() * (benchmarkQuote.getBid() - entryTransaction.getExecutionPrice());
            case SPREAD_HUNT:
                DexOfferLevel entrySizeLevel = priceRecord.getPrimaryDexOfferRT().getBidLevels().get(positionSize);
                return entryTransaction.getActualAmountOut() * (entrySizeLevel.getPrice() - entryTransaction.getExecutionPrice());
            case DEX_ARBITRAGE:
                return 0.0;
            case BINANCE_SHORT:
                return (entryTransaction.getActualAmountOut() * (benchmarkQuote.getAsk()) - entryTransaction.getRequestedAmountIn());
            case BINANCE_LONG:
                return (entryTransaction.getActualAmountOut() * (benchmarkQuote.getBid()) - entryTransaction.getRequestedAmountIn());
            case BINANCE_MARGIN_EXIT:
            case BINANCE_MARGIN_SPOT_EXIT:
                return entryTransaction.getActualAmountOut() * (benchmarkQuote.getBid() - entryTransaction.getExecutionPrice());
            default:
                throw new IllegalStateException(String.format("Unsupported strategyType %s", strategyType));
        }
    }

    public Page<SwapPosition> getEntryErrorPositions(PageRequest pageRequest) {
        return swapPositionRepository.getEntryErrorPositions(pageRequest);
    }

    public Page<SwapPosition> getClosedPositions(PageRequest pageRequest) {
        return swapPositionRepository.getClosedPositions(pageRequest);
    }

    public void deleteById(String positionId) {
        SwapPosition swapPosition = swapPositionRepository.getById(positionId);

        String entryTransactionId = swapPosition.getEntryTransactionId();
        if (entryTransactionId != null) {
            swapTransactionRepository.deleteById(entryTransactionId);
        }

        String exitTransactionId = swapPosition.getExitTransactionId();
        if (exitTransactionId != null) {
            swapTransactionRepository.deleteById(exitTransactionId);
        }

        String binanceDepositTransactionId = swapPosition.getBinanceDepositTransactionId();
        if (binanceDepositTransactionId != null) {
            swapTransactionRepository.deleteById(binanceDepositTransactionId);
        }

        swapPositionRepository.deleteById(positionId);
    }

    public void closeById(String positionId) {
        SwapPosition swapPosition = swapPositionRepository.getById(positionId);
        String exitTransactionId = swapPosition.getExitTransactionId();
        if (exitTransactionId != null) {
            SwapTransaction exitTransaction = swapTransactionRepository.getById(exitTransactionId);
            if (!exitTransaction.getStatus().isError()) {
                throw new UnsupportedOperationException(String.format("You're trying to close position with existing exit transaction of status %s", exitTransaction.getStatus()));
            } else { // delete an existing 'error' transaction
                swapTransactionRepository.deleteById(exitTransactionId);
                swapPosition.setExitTransactionId(null);
                swapPositionRepository.save(swapPosition);
            }
        }

        Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());
        PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument);

        swapPosition.setManuallyClosed(true);
        // todo nice to synchronize with engine's closePosition() call
        StrategiesFactory.getStrategy(context, swapPosition.getStrategyType()).closePosition(swapPosition, priceRecord, instrument);
    }
}
