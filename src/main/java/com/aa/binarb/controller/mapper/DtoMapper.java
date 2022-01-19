package com.aa.binarb.controller.mapper;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.aa.binarb.controller.dto.HealthMonitorDto;
import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.dto.SwapTransactionDto;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.PriceRecorder;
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
    private final PriceRecorder priceRecorder;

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

        healthMonitorDto.setCurrentBinanceQuotesCallTime(healthMonitor.getCurrentBinanceQuotesCallTime().get());
        healthMonitorDto.setMaxBinanceQuotesCallTime(healthMonitor.getMaxBinanceQuotesCallTime().get());
        healthMonitorDto.setAvgBinanceQuotesCallTime((int) healthMonitor.getAvgBinanceQuotesCallTime().get());

        healthMonitorDto.setCurrentBinanceProcessingTime(healthMonitor.getCurrentBinanceProcessingTime().get());
        healthMonitorDto.setMaxBinanceProcessingTime(healthMonitor.getMaxBinanceProcessingTime().get());
        healthMonitorDto.setAvgBinanceProcessingTime((int) healthMonitor.getAvgBinanceProcessingTime().get());

        // instruments statistics
        Map<String, Double> diffPercentDto = healthMonitor.getCurrentDiffPercent().entrySet().stream().collect(Collectors
                .toMap(entry -> entry.getKey().toString(), Map.Entry::getValue, (a, b) -> b, () -> new HashMap<>(healthMonitor.getCurrentDiffPercent().size())));
        healthMonitorDto.setCurrentDiffPercent(diffPercentDto);

        Map<String, Double> positiveDiffPercent = diffPercentDto.entrySet().stream().filter(e -> e.getValue() > 0.0).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> b));
        healthMonitorDto.setCurrentPositiveDiffPercent(positiveDiffPercent);

        Map<String, Long> currentTimeLagSeconds = new HashMap<>();
        Map<String, Double> positiveOppositeDiff = new HashMap<>();
        Map<String, Double> currentDexSpread = new HashMap<>();

        Map<InstrumentKey, PriceRecord> lastPrices = priceRecorder.getLastPrices();
        for (Map.Entry<InstrumentKey, PriceRecord> entry : lastPrices.entrySet()) {
            String instrument = entry.getKey().toString();
            PriceRecord priceRecord = entry.getValue();
            long diffSeconds = (priceRecord.getPrimaryDexTime().getTime() - priceRecord.getBenchmarkTime().getTime()) / 1000;
            if (Math.abs(diffSeconds) > 300) { // > 5 min
                currentTimeLagSeconds.put(instrument, diffSeconds);
            }

            double oppositeDiffVal = 100.0 * (priceRecord.getPrimaryDexBid() - priceRecord.getBenchmarkAsk()) / priceRecord.getPrimaryDexBid();
            if (oppositeDiffVal > 0.0) {
                positiveOppositeDiff.put(instrument, oppositeDiffVal);
            }
            currentDexSpread.put(instrument, 100.0 * (priceRecord.getPrimaryDexAsk() - priceRecord.getPrimaryDexBid()) / priceRecord.getPrimaryDexAsk());
        }
        healthMonitorDto.setCurrentTimeLagSeconds(currentTimeLagSeconds);
        healthMonitorDto.setCurrentPositiveOppositeDiffPercent(positiveOppositeDiff);
        healthMonitorDto.setCurrentDexSpread(currentDexSpread);

        return healthMonitorDto;
    }
}
