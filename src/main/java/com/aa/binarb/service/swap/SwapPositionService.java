package com.aa.binarb.service.swap;

import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SwapPositionService {

    private final SwapPositionRepository swapPositionRepository;
    private final SwapTransactionRepository swapTransactionRepository;

    public void deleteById(String positionId) {
        SwapPosition swapPosition = swapPositionRepository.getById(positionId);
        String entryPosId = swapPosition.getEntryTransactionId();
        if (entryPosId != null) {
            swapTransactionRepository.deleteById(entryPosId);
        }
        String exitPosId = swapPosition.getEntryTransactionId();

        if (exitPosId != null) {
            swapTransactionRepository.deleteById(exitPosId);
        }
        swapPositionRepository.deleteById(positionId);
    }
}
