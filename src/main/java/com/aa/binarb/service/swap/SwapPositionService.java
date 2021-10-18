package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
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
    private final PriceRecorder priceRecorder;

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
            swapTransactionRepository.deleteById(exitTransactionId);
            swapPosition.setExitTransactionId(null);
            swapPositionRepository.save(swapPosition);
        }
        PriceRecord priceRecord = priceRecorder.getLatest(swapPosition.getInstrument());
        binarbExecutionManager.closePosition(swapPosition, priceRecord);
    }
}
