package com.aa.binarb.service.swap;

import java.util.EnumSet;
import java.util.List;

import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import static com.aa.binarb.domain.transaction.TransactionStatus.CREATED;
import static com.aa.binarb.domain.transaction.TransactionStatus.FINISHED;
import static com.aa.binarb.domain.transaction.TransactionStatus.IN_PROGRESS;

@Service
@RequiredArgsConstructor
public class SwapPositionCoreService {
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionCustomRepository swapPositionCustomRepository;

    public int getProgressPositionsAmountOfQuoteCurrency(String quoteCurrency) {
        List<SwapPosition> activePositions = swapPositionCustomRepository.getActivePositions();
        int amount = 0;
        for (SwapPosition activePosition : activePositions) {
            if (activePosition.getInstrument().endsWith(quoteCurrency)) {
                String entryTransactionId = activePosition.getEntryTransactionId();
                if (entryTransactionId != null) {
                    SwapTransaction swapTransaction = swapTransactionRepository.getById(entryTransactionId);
                    if (EnumSet.of(CREATED, IN_PROGRESS, FINISHED).contains(swapTransaction.getStatus())) {
                        ++amount;
                    }
                }
            }
        }
        return amount;
    }
}
