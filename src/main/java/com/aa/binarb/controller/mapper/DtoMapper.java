package com.aa.binarb.controller.mapper;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.aa.binarb.controller.dto.DexServerHealthMonitorDto;
import com.aa.binarb.controller.dto.HealthMonitorDto;
import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.dto.SwapTransactionDto;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.dexserver.DexServerHealthMonitor;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.util.ReflectionUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DtoMapper {
    private final SwapTransactionRepository swapTransactionRepository;

    public SwapTransactionDto toDto(SwapTransaction swapTransaction) throws InvocationTargetException, IllegalAccessException {
        SwapTransactionDto swapTransactionDto = new SwapTransactionDto();
        ReflectionUtil.resetProperties(swapTransaction, swapTransactionDto);
        return swapTransactionDto;
    }

    public List<SwapPositionDto> toDtoList(List<SwapPosition> swapPositions) throws InvocationTargetException, IllegalAccessException {
        Map<String, SwapPosition> posMap =
                swapPositions.stream().collect(Collectors.toMap(SwapPosition::getId, sp -> sp, (a, b) -> b, LinkedHashMap::new)); // yes LinkedHasMap
        List<SwapTransaction> swapTransactions = swapTransactionRepository.findByPositionIdIn(new ArrayList<>(posMap.keySet()));

        Map<String, SwapPositionDto> dtoMap = new LinkedHashMap<>(posMap.size());
        for (Map.Entry<String, SwapPosition> entry : posMap.entrySet()) {
            dtoMap.put(entry.getKey(), ReflectionUtil.resetProperties(entry.getValue(), new SwapPositionDto()));
        }

        for (SwapTransaction swapTransaction : swapTransactions) {
            SwapPositionDto swapPosition = dtoMap.get(swapTransaction.getPositionId());
            SwapTransactionDto swapTransactionDto = toDto(swapTransaction);
            if (swapTransaction.getTransactionType() == TransactionType.ENTRY) {
                swapPosition.setEntryTransaction(swapTransactionDto);
            } else {
                swapPosition.setExitTransaction(swapTransactionDto);
            }
        }
        return new ArrayList<>(dtoMap.values());
    }

    public Page<SwapPositionDto> toDtoPage(Page<SwapPosition> swapPositionPage) throws InvocationTargetException, IllegalAccessException {
        return new PageImpl<>(toDtoList(swapPositionPage.getContent()), swapPositionPage.getPageable(), swapPositionPage.getTotalElements());
    }

    public HealthMonitorDto toDto(HealthMonitor healthMonitor){
        HealthMonitorDto healthMonitorDto = new HealthMonitorDto();

        // Engine performance statistics
        healthMonitorDto.setCurrentEngineIterationTime(healthMonitor.getCurrentEngineIterationTime().get());
        healthMonitorDto.setMaxEngineIterationTime(healthMonitor.getMaxEngineIterationTime().get());
        healthMonitorDto.setAvgEngineIterationTime(healthMonitor.getAvgEngineIterationTime().get());

        // instruments statistics
        healthMonitorDto.setCurrentDiffPercent(healthMonitor.getCurrentDiffPercent());
        healthMonitorDto.setIlliquidInstruments(healthMonitor.getIlliquidInstruments());

        Map<String, Double> positiveDiffPercent = healthMonitor.getCurrentDiffPercent().entrySet().stream().filter(e -> e.getValue() > 0.0).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> b));
        healthMonitorDto.setCurrentPositiveDiffPercent(positiveDiffPercent);

        return healthMonitorDto;
    }

    public DexServerHealthMonitorDto toDto(DexServerHealthMonitor dexServerHealthMonitor) {
        DexServerHealthMonitorDto dexServerHealthMonitorDto = new DexServerHealthMonitorDto();
        // Dex Price Server statistics

        dexServerHealthMonitorDto.setAvgDexServerIterationTime(dexServerHealthMonitor.getAvgDexServerIterationTime().get());
        dexServerHealthMonitorDto.setCurrentDexServerIterationTime(dexServerHealthMonitor.getCurrentDexServerIterationTime().get());
        dexServerHealthMonitorDto.setMaxDexServerIterationTime(dexServerHealthMonitor.getMaxDexServerIterationTime().get());

        dexServerHealthMonitorDto.setCurrentDexPriceAPICallTime(dexServerHealthMonitor.getCurrentDexPriceAPICallTime().get());
        dexServerHealthMonitorDto.setAvgDexPriceAPICallTime(dexServerHealthMonitor.getAvgDexPriceAPICallTime().get());
        dexServerHealthMonitorDto.setMaxDexPriceAPICallTime(dexServerHealthMonitor.getMaxDexPriceAPICallTime().get());

        dexServerHealthMonitorDto.setCurrentDexPriceAPISynchronousCallsAmount(dexServerHealthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().get());
        dexServerHealthMonitorDto.setMaxDexPriceAPISynchronousCallsAmount(dexServerHealthMonitor.getMaxDexPriceAPISynchronousCallsAmount().get());
        dexServerHealthMonitorDto.setAvgDexPriceAPISynchronousCallsAmount(dexServerHealthMonitor.getAvgDexPriceAPISynchronousCallsAmount().get());

        dexServerHealthMonitorDto.setErrorResponseAmount(dexServerHealthMonitor.getErrorResponseAmount().get());

        return dexServerHealthMonitorDto;

    }
}
