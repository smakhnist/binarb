package com.aa.binarb.service.ui;

import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.SwapPositionCustomRepository;
import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.domain.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class SwapPositionsUIService {
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionCustomRepository swapPositionCustomRepository;


    public List<SwapPosition> getActivePositions() {
        List<SwapPosition> result = swapPositionCustomRepository.getActivePositions();
        return populateTransactions(result);
    }

    public List<SwapPosition> getClosedPositions() {
        List<SwapPosition> result = swapPositionCustomRepository.getClosedPositions();
        return populateTransactions(result);
    }

    private ArrayList<SwapPosition> populateTransactions(List<SwapPosition> result) {
        Map<String, SwapPosition> posMap = result.stream().collect(Collectors.toMap(SwapPosition::getId, sp -> sp, (a, b) -> b, LinkedHashMap::new)); // yes LinkedHasMap
        List<SwapTransaction> swapTransactions = swapTransactionRepository.findByPositionIdIn(new ArrayList<>(posMap.keySet()));
        for (SwapTransaction swapTransaction : swapTransactions){
            SwapPosition swapPosition = posMap.get(swapTransaction.getPositionId());
            if (swapTransaction.getTransactionType() == TransactionType.ENTRY){
                swapPosition.setEntryTransaction(swapTransaction);
            } else {
                swapPosition.setExitTransaction(swapTransaction);
            }
        }
        return new ArrayList<>(posMap.values());
    }

}
