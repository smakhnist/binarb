package com.aa.binarb.service.swap;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class SwapPositionService {
    private final SwapPositionRepository swapPositionRepository;
    private final SwapPositionCustomRepository swapPositionCustomRepository;
    private final SwapTransactionRepository swapTransactionRepository;
    private final BinarbExecutionManager binarbExecutionManager;
    private final PriceRecordSupplier priceRecordSupplier;
    private final InstrumentRepository instrumentRepository;
    private final PnlAndSpreadCalculator pnlAndSpreadCalculator;
    private final DatabankService databankService;

    public List<SwapPosition> getActivePositions() {
        List<SwapPosition> activePositions = swapPositionCustomRepository.getActivePositions();

        List<String> activePositionIds = activePositions.stream().map(swapPosition -> swapPosition.getId()).collect(Collectors.toList());
        List<SwapTransaction> swapTransactions = swapTransactionRepository.findByPositionIdIn(activePositionIds);
        Map<String, SwapTransaction> swapTransactionMap = swapTransactions.stream().collect(Collectors.toMap(SwapTransaction::getId, st -> st, (a, b) -> b));

        List<String> instrumentIds = activePositions.stream().map(swapPosition -> swapPosition.getInstrumentId()).collect(Collectors.toList());
        List<Instrument> instruments = instrumentRepository.findByIdIn(instrumentIds);
        Map<String, Instrument> instrumentMap = instruments.stream().collect(Collectors.toMap(Instrument::getId, instrument -> instrument, (a, b) -> b));

        for (SwapPosition swapPosition : activePositions) {
            if (PositionStatus.ACTIVE_POSITION_STATUSES_SET.contains(swapPosition.getPositionStatus())) {
                SwapTransaction entryTransaction = swapTransactionMap.get(swapPosition.getEntryTransactionId());
                Instrument instrument = instrumentMap.get(swapPosition.getInstrumentId());
                PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument, System.currentTimeMillis());
                double pnl = pnlAndSpreadCalculator.currentPnl(priceRecord, entryTransaction.getActualAmountOut());
                swapPosition.setPnl(pnl);
                String quoteCurrency = instrument.getQuoteCurrency();
                if (!isStableQuoteCurrency(quoteCurrency)) {
                    String quoteCurrencyPair = quoteCurrency + "USDT";
                    try {
                        DatabankQuote databankQuote = databankService.latest(quoteCurrency + "USDT");
                        swapPosition.setPnlUsd(databankQuote.getBid());
                    } catch (Exception e) {
                        log.error("Unable to retrieve quoteCurrencyPair {}", quoteCurrency, e);
                    }
                } else {
                    swapPosition.setPnlUsd(pnl);
                }
            }
        }
        return activePositions;
    }

    private boolean isStableQuoteCurrency(String quoteCurrency) {
        return Set.of("USD", "USDT", "BUSD").contains(quoteCurrency.toUpperCase());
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

        Instrument instrument = instrumentRepository.getById(swapPosition.getInstrumentId());
        PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument, System.currentTimeMillis());

        // todo nice to synchronize with engine's closePosition() call
        binarbExecutionManager.closePosition(swapPosition, priceRecord);
    }
}
