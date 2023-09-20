package com.aa.binarb.controller.mapper;

import com.aa.binarb.controller.dto.CurrMaxAvgDto;
import com.aa.binarb.controller.dto.HealthMonitorDto;
import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.dto.SwapTransactionDto;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.util.CurrMaxAvg;
import com.aa.binarb.util.ReflectionUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Component;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class DtoMapper {
    private final SwapTransactionRepository swapTransactionRepository;
    private final HealthMonitor healthMonitor;

    public SwapTransactionDto toDto(SwapTransaction swapTransaction) throws InvocationTargetException, IllegalAccessException {
        SwapTransactionDto swapTransactionDto = new SwapTransactionDto();
        ReflectionUtil.resetProperties(swapTransaction, swapTransactionDto);

        // populating transaction execution block number
        Integer blockNumber = swapTransaction.getTransactionReceiptResponse() != null
                && swapTransaction.getTransactionReceiptResponse().getTransactionReceipt() != null
                && swapTransaction.getTransactionReceiptResponse().getTransactionReceipt().getBlockNumber() != null
                ? swapTransaction.getTransactionReceiptResponse().getTransactionReceipt().getBlockNumber().intValue() : null;
        swapTransactionDto.setBlockNumber(blockNumber);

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
            switch (swapTransaction.getTransactionType()){
                case ENTRY:
                case BINANCE_MARGIN_OPEN:
                    swapPosition.setEntryTransaction(swapTransactionDto);
                    break;
                case EXIT:
                case BINANCE_CEX_EXECUTION:
                case BINANCE_MARGIN_CLOSE:
                    swapPosition.setExitTransaction(swapTransactionDto);
                    break;
                case BINANCE_TRANSFER:
                    swapPosition.setBinanceDepositTransaction(swapTransactionDto);
                    break;
                case BINANCE_WITHDRAW:
                case BINANCE_BNB_WITHDRAW:
                    swapPosition.setBinanceWithdrawTransaction(swapTransactionDto);
                    break;
                case DEPOSIT_CONTRACT:
                    swapPosition.setDepositContractTransaction(swapTransactionDto);
                    break;
                default:
                    throw new IllegalStateException(String.format("Unexpected transaction type '%s'", swapTransaction.getTransactionType()));
            }
        }
        return new ArrayList<>(dtoMap.values());
    }

    public Page<SwapPositionDto> toDtoPage(Page<SwapPosition> swapPositionPage) throws InvocationTargetException, IllegalAccessException {
        return new PageImpl<>(toDtoList(swapPositionPage.getContent()), swapPositionPage.getPageable(), swapPositionPage.getTotalElements());
    }

    public CurrMaxAvgDto toDto(CurrMaxAvg currMaxAvg){
        CurrMaxAvgDto dto = new CurrMaxAvgDto();
        dto.setMax(currMaxAvg.getMax().get());
        dto.setCurrent(currMaxAvg.getCurrent().get());
        dto.setAvg((long)currMaxAvg.getAvg().get());
        return dto;
    }

    public HealthMonitorDto toDto(HealthMonitor healthMonitor){
        HealthMonitorDto healthMonitorDto = new HealthMonitorDto();

        healthMonitorDto.setLastDexRTUpdateTime(new Date(healthMonitor.getLastDexRTUpdateTime().get()));

        // instruments statistics
        Map<String, Double> diffPercentDto = healthMonitor.getCurrentDiffPercent().entrySet().stream().collect(Collectors
                .toMap(entry -> entry.getKey(), Map.Entry::getValue, (a, b) -> b, () -> new HashMap<>(healthMonitor.getCurrentDiffPercent().size())));
        healthMonitorDto.setCurrentDiffPercent(diffPercentDto);

        healthMonitorDto.setMultiDexRequestCallTime(toDto(healthMonitor.getMultiDexRequestCallTime()));

        healthMonitorDto.setDexArbRequestCallTime(toDto(healthMonitor.getDexArbRequestCallTime()));

        healthMonitorDto.setDexArbCallsPerBlock(toDto(healthMonitor.getDexArbCallsPerBlock()));
        healthMonitorDto.setDexRTPricesDiffSeconds(toDto(healthMonitor.getDexRTPricesDiffSeconds()));

        Map<String, Double> positiveDiffPercentDto = healthMonitor.getCurrentDiffPercent().entrySet().stream().filter(e -> e.getValue() > 0.0)
                .collect(Collectors.toMap(e -> e.getKey().toString(), Map.Entry::getValue, (a, b) -> b));
        healthMonitorDto.setCurrentPositiveDiffPercent(positiveDiffPercentDto);

        healthMonitorDto.setLastPriceAggregatorUpdateTimes(healthMonitor.getLastPriceAggregatorUpdateTimes().entrySet().stream().collect(Collectors.toMap(e -> e.getKey().toString(), e -> new Date(e.getValue().longValue()), (a, b) -> b)));

        Map<String, Long> currentTimeLagSeconds = new HashMap<>();

        Map<String, PriceRecord> lastPrices = healthMonitor.getLastPrices();
        for (Map.Entry<String, PriceRecord> entry : lastPrices.entrySet()) {
            String instrument = entry.getKey();
            PriceRecord priceRecord = entry.getValue();
            if (priceRecord.getBenchmarkQuotes() != null) {
                long diffSeconds = (priceRecord.getPrimaryDexOfferRT().getTime() - ((PriceQuote) priceRecord.getBenchmarkQuotes().values().toArray()[0]).getTime()) / 1000;
                if (Math.abs(diffSeconds) > 300) { // > 5 min
                    currentTimeLagSeconds.put(instrument, diffSeconds);
                }
            }
        }
        healthMonitorDto.setCurrentTimeLagSeconds(currentTimeLagSeconds);

        return healthMonitorDto;
    }
}
