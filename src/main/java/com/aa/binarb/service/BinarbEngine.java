package com.aa.binarb.service;


import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.exception.RetrievePriceException;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dex.DEXPriceService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.swap.BinarbExecutionManager;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbEngine {
    private final SwapTransactionRepository transactionRepository;
    private final InstrumentRepository instrumentRepository;
    private final BinarbExecutionManager binarbExecutionManager;
    private final PriceRecorder priceRecorder;
    private final PriceRecordSupplier priceRecordSupplier;

    private final Map<String, SwapPosition> activePositions = new HashMap<>();
    private final Map<String, Long> lastSignalTimeMap = new HashMap<>();


    @ReloadableValue("${binarb.delay.between.price.requests}")
    private int DELAY_BETWEEN_REQUESTS;

    @Scheduled(fixedDelayString = "${binarb.scheduled.fixed.delay}")
    void process() {
        log.info("Getting prices started");

        List<Instrument> instruments = instrumentRepository.findAll(); // todo nice to cache it
        for (Instrument instrument : instruments) {
            try {
                processInstrument(instrument);
                Thread.sleep(DELAY_BETWEEN_REQUESTS);
            } catch (Exception e) {
                log.error(String.format("Exception during process instrument %s", instrument.getDatabankInstrument()), e);
            }
        }
        log.info("Getting prices ended");
    }

    private void processInstrument(Instrument instrument) {
        PriceRecord priceRecord = priceRecordSupplier.buildPriceRecord(instrument, lastSignalTimeMap.get(instrument.getDatabankInstrument()));
        SwapPosition activeSwapPosition = getActivePosition(instrument);

        if (activeSwapPosition != null) {
            if (binarbExecutionManager.checkClosePosition(activeSwapPosition, priceRecord)) {
                log.info(String.format("got close condition for %s", instrument.getDatabankInstrument()));
                binarbExecutionManager.closePosition(activeSwapPosition, priceRecord);
            }
        } else {
            if (binarbExecutionManager.checkEntryPosition(priceRecord)) {
                log.info(String.format("got signal on %s", instrument.getDatabankInstrument()));
                SwapPosition newPosition = binarbExecutionManager.openPosition(instrument, priceRecord);
                activePositions.put(instrument.getDatabankInstrument(), newPosition);
                lastSignalTimeMap.put(instrument.getDatabankInstrument(), System.currentTimeMillis());
            }
        }
        priceRecorder.save(instrument.getDatabankInstrument(), priceRecord);
    }

    private SwapPosition getActivePosition(Instrument instrument) {
        String databankInstrument = instrument.getDatabankInstrument();
        SwapPosition swapPosition = activePositions.get(databankInstrument);
        if (StringUtils.isEmpty(swapPosition.getExitTransactionId())) { // no ExitTransactionId - it's definitely empty
            return null;
        }
        Optional<SwapTransaction> exitTransactionOptional = transactionRepository.findById(swapPosition.getExitTransactionId());
        if (exitTransactionOptional.isPresent()) {
            SwapTransaction exitTransaction = exitTransactionOptional.get();
            if (exitTransaction.getStatus().isAccomplished()) {
                activePositions.remove(databankInstrument);
                lastSignalTimeMap.remove(databankInstrument);
                return null;
            } else {
                return swapPosition;
            }
        } else { // unlikely it's possible scenario, but let's log
            log.error("Unable to find exit transaction with id {} in database for active position of {}", swapPosition.getExitTransactionId(), databankInstrument);
            activePositions.remove(databankInstrument);
            return null;
        }
    }
}
