package com.aa.binarb.service.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.dto.SwapTransactionDto;
import com.aa.binarb.controller.mapper.DtoMapper;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SwapPositionsUIService {
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionCustomRepository swapPositionCustomRepository;
    private final DtoMapper dtoMapper;


    public List<SwapPositionDto> getActivePositions() {
        List<SwapPosition> result = swapPositionCustomRepository.getActivePositions();
        return populateTransactions(result);
    }

    public List<SwapPositionDto> getClosedPositions() {
        List<SwapPosition> result = swapPositionCustomRepository.getClosedPositions();
        return populateTransactions(result);
    }

    private List<SwapPositionDto> populateTransactions(List<SwapPosition> result) {
        Map<String, SwapPosition> posMap = result.stream().collect(Collectors.toMap(SwapPosition::getId, sp -> sp, (a, b) -> b, LinkedHashMap::new)); // yes LinkedHasMap
        List<SwapTransaction> swapTransactions = swapTransactionRepository.findByPositionIdIn(new ArrayList<>(posMap.keySet()));

        Map<String, SwapPositionDto> dtoMap = new LinkedHashMap<>(posMap.size());
        posMap.forEach((posId, position) -> dtoMap.put(posId, dtoMapper.toDto(position)));

        for (SwapTransaction swapTransaction : swapTransactions) {
            SwapPositionDto swapPosition = dtoMap.get(swapTransaction.getPositionId());
            SwapTransactionDto swapTransactionDto = dtoMapper.toDto(swapTransaction);
            if (swapTransaction.getTransactionType() == TransactionType.ENTRY) {
                swapPosition.setEntryTransaction(swapTransactionDto);
            } else {
                swapPosition.setExitTransaction(swapTransactionDto);
            }
        }
        return new ArrayList<>(dtoMap.values());
    }

}
