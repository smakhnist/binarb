package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.PriceRecorder;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SwapPositionService {

    private final SwapPositionRepository swapPositionRepository;
    private final SwapTransactionRepository swapTransactionRepository;
    private final BinarbExecutionManager binarbExecutionManager;
    private final PriceRecordSupplier priceRecordSupplier;
    private final InstrumentRepository instrumentRepository;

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
