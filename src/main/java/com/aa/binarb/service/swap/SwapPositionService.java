package com.aa.binarb.service.swap;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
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
            if (swapPosition.getEntryTransactionId() != null) {
                SwapTransaction entryTransaction = swapTransactionMap.get(swapPosition.getEntryTransactionId());
                if (entryTransaction.getStatus() == TransactionStatus.FINISHED) {
                    Instrument instrument = instrumentMap.get(swapPosition.getInstrumentId());
                    PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument, System.currentTimeMillis());
                    if (priceRecord.getPrimaryDexBid() != null) {
                        double pnl = pnlAndSpreadCalculator.currentPnl(priceRecord, entryTransaction.getActualAmountOut());
                        swapPosition.setPnl(pnl);
                        Double quoteCurrencyPrice = QuoteCurrencyHelper.getQuoteCurrencyPrice(databankService, instrument.getQuoteCurrency());
                        if (quoteCurrencyPrice != null) {
                            swapPosition.setPnlUsd(pnl * quoteCurrencyPrice);
                        }
                    }
                }
            }
        }
        return activePositions;
    }

    public Page<SwapPosition> getClosedPositions(PageRequest pageRequest) {
        Page<SwapPosition> closedPositionsPage = swapPositionCustomRepository.getClosedPositions(pageRequest);
        List<SwapPosition> closedPositions = closedPositionsPage.getContent();

        List<String> closedPositionIds = closedPositions.stream().map(sp -> sp.getId()).collect(Collectors.toList());
        List<SwapTransaction> swapTransactions = swapTransactionRepository.findByPositionIdIn(closedPositionIds);
        Map<String, SwapTransaction> swapTransactionMap = swapTransactions.stream().collect(Collectors.toMap(SwapTransaction::getId, st -> st, (a, b) -> b));
        for (SwapPosition swapPosition : closedPositions) {
            if (swapPosition.getExitTransactionId() != null) {
                SwapTransaction exitTransaction = swapTransactionMap.get(swapPosition.getExitTransactionId());
                if (exitTransaction.getStatus() == TransactionStatus.FINISHED) {
                    double pnl = exitTransaction.getExecutionPrice() * exitTransaction.getActualAmountOut();
                    swapPosition.setPnl(pnl);
                    if (swapPosition.getQuoteCurrencyUsd() != null) {
                        swapPosition.setPnlUsd(pnl * swapPosition.getQuoteCurrencyUsd());
                    }
                }
            }
        }
        return closedPositionsPage;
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
