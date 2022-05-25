package com.aa.binarb.service;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.PostConstruct;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.pricerecord.PriceRecordSupplier;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.BinarbExecutionManager;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbEngine {
    private final SwapTransactionRepository transactionRepository;
    private final InstrumentRepository instrumentRepository;
    private final BinarbExecutionManager binarbExecutionManager;
    private final SwapPositionRepository swapPositionRepository;
    private final SwapPositionCustomRepository swapPositionCustomRepository;
    private final PriceRecorder priceRecorder;
    private final PriceRecordSupplier priceRecordSupplier;
    private final HealthMonitor healthMonitor;
    private final AuditService auditService;

    private final Map<InstrumentKey, String> activePositions = new HashMap<>(); // instrument.key -> positionId
    private final Map<InstrumentKey, List<SwapPosition>> errorPositions = new HashMap<>();

    @ReloadableValue("${binarb.trading.maxSimultaneousTransactionsPerCoreCurrency}")
    private Integer MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY;

    @ReloadableValue("${binarb.max.error.positions}")
    private int MAX_ERROR_POSITIONS_BY_INSTR;

    @ReloadableValue("${binarb.max.error.window.minutes}")
    private int MAX_ERROR_WINDOW_MINUTES;

    @PostConstruct
    private void init() {
        List<Instrument> instruments = instrumentRepository.findAll();
        List<String> filteredOut = new ArrayList<>();
        for (Iterator<Instrument> iterator = instruments.iterator(); iterator.hasNext(); ) {
            Instrument i = iterator.next();
            boolean filteredOutBool = ConfigurationConstants.SUPPORTED_QUOTE_CURRENCIES.stream().noneMatch(quoteCurrency -> i.getPair().endsWith(quoteCurrency));
            if (filteredOutBool) {
                filteredOut.add(i.getPair());
                iterator.remove();
            }
        }
        if (!filteredOut.isEmpty()) {
            log.info("following pairs will be excluded due to not consistent with SUPPORTED_QUOTE_CURRENCIES list {}", filteredOut);
        }

        Set<InstrumentKey> supportedPairs = instruments.stream().map(Instrument::getKey).collect(Collectors.toSet());

        List<SwapPosition> activePositionsList = swapPositionCustomRepository.getActivePositions();

        for (SwapPosition swapPosition : activePositionsList) {
            InstrumentKey instrumentKey = new InstrumentKey(swapPosition.getInstrument(), swapPosition.getDexInfo());
            if (supportedPairs.contains(instrumentKey)) {
                log.info("Active position {} with id {} has been restored on starting", swapPosition.getInstrument(), swapPosition.getId());
                activePositions.put(instrumentKey, swapPosition.getId());
            }
        }
    }

    public void start() {
        List<Instrument> instruments = instrumentRepository.findAll();
        EngineStatus status = getStatus();
        if (status != EngineStatus.STOPPED) {
            throw new UnsupportedOperationException(String.format("Engine isn't stopped. Status: '%s'", status));
        }
        priceRecordSupplier.addFeedListener((instrument, priceRecord, multiplier) -> processInstrument(instrument, priceRecord, multiplier));
        priceRecordSupplier.start(instruments);
    }

    public void stop() {
        priceRecordSupplier.stop();
    }

    public EngineStatus getStatus() {
        if (priceRecordSupplier.isRunning()){
            return EngineStatus.RUNNING;
        } else {
            return EngineStatus.STOPPED;
        }
    }

    private void processInstrument(Instrument instrument, PriceRecord priceRecord, double sizeMultiplier) {
        SwapPosition activeSwapPosition = getActivePosition(instrument.getKey());

        if (activeSwapPosition != null) {
            if (binarbExecutionManager.checkClosePosition(activeSwapPosition, priceRecord)) {
                log.info("got close condition for {}", instrument.getPair());
                binarbExecutionManager.closePosition(activeSwapPosition, priceRecord, instrument);
            }
        } else {
            if (binarbExecutionManager.checkEntryPosition(priceRecord, instrument, sizeMultiplier)) {
                int errorsForInstr = getErrorPositionsByInstr(instrument.getKey());
                if (errorsForInstr < MAX_ERROR_POSITIONS_BY_INSTR) {
                    priceRecordSupplier.onEntrySignal(priceRecord, instrument);
                    log.info(String.format("got signal on %s", instrument.getPair()));

                    if (checkMaxSimultaneousTransactionsPerCoreCurrencyCheck(instrument)) {
                        SwapPosition newPosition = binarbExecutionManager.openPosition(instrument, priceRecord, sizeMultiplier);
                        activePositions.put(instrument.getKey(), newPosition.getId());
                    }
                } else {
                    log.info("Skip trade because current error positions is {}", errorsForInstr);
                }
            }
        }
        priceRecorder.save(instrument.getKey(), priceRecord, sizeMultiplier);
        healthMonitor.getCurrentDiffPercent().put(instrument.getKey(), priceRecord.calculateAndGetDiffPercent());
    }

    private SwapPosition getActivePosition(InstrumentKey instrumentKey) {
        String positionId = activePositions.get(instrumentKey);
        if (positionId != null) {
            handleActivePositions(instrumentKey, positionId);
            return swapPositionRepository.findById(positionId).orElse(null);
        } else {
            return null;
        }
    }

    private void handleActivePositions(InstrumentKey instrumentKey, String positionId) {
        SwapPosition swapPosition;

        // if position was deleted (by admin) from db
        Optional<SwapPosition> swapPositionOptional = swapPositionRepository.findById(positionId);
        if (swapPositionOptional.isEmpty()) {
            activePositions.remove(instrumentKey);
            return;
        } else {
            swapPosition = swapPositionOptional.get();

            if (swapPosition.getPositionStatus() == PositionStatus.SWAP_ERROR) {
                activePositions.remove(instrumentKey);

                errorPositions.putIfAbsent(instrumentKey, new ArrayList<>());
                errorPositions.get(instrumentKey).add(swapPosition);
                return;
            }
        }

        if (!StringUtils.isEmpty(swapPosition.getExitTransactionId())) {
            Optional<SwapTransaction> exitTransactionOptional = transactionRepository.findById(swapPosition.getExitTransactionId());
            if (exitTransactionOptional.isPresent()) {
                SwapTransaction exitTransaction = exitTransactionOptional.get();
                if (exitTransaction.getStatus().isAccomplished()) {
                    activePositions.remove(instrumentKey);
                }
            } else { // unlikely it's possible scenario, but let's log
                log.error("Unable to find exit transaction with id {} in database for active position of {}", swapPosition.getExitTransactionId(), instrumentKey);
                activePositions.remove(instrumentKey);
            }
        }
    }

    private int getErrorPositionsByInstr(InstrumentKey instrumentKey) {
        List<SwapPosition> positions = errorPositions.get(instrumentKey);
        if (!CollectionUtils.isEmpty(positions)) {
            long maxErrorWindowTime = System.currentTimeMillis() - MAX_ERROR_WINDOW_MINUTES * 60L * 1000L;
            positions.removeIf(swapPosition -> swapPosition.getCreatedDate().getTime() < maxErrorWindowTime);
            return positions.size();
        }else {
            return 0;
        }
    }

    private boolean checkMaxSimultaneousTransactionsPerCoreCurrencyCheck(Instrument instrument) {
        if (MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY != null){
            String quoteCurrency = instrument.getQuoteCurrency();
            int progressPositionsAmountOfQuoteCurrency = getProgressPositionsAmountOfQuoteCurrency(quoteCurrency);
            if (progressPositionsAmountOfQuoteCurrency >= MAX_SIMULTANEOUS_TRANSACTIONS_PER_CORE_CURRENCY) {
                log.info("There are already {} simultaneous positions in progress for quote currency {}", progressPositionsAmountOfQuoteCurrency, quoteCurrency);
                return false;
            }
        }
        return true;
    }

    private int getProgressPositionsAmountOfQuoteCurrency(String quoteCurrency) {
        int amount = 0;
        for (InstrumentKey instrumentKey : activePositions.keySet()){
            if (quoteCurrency.equals(Instrument.getQuoteCurrency(instrumentKey.getPair()))) {
                ++amount;
            }
        }
        return amount;
    }
}
