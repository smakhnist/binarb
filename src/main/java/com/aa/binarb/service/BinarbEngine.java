package com.aa.binarb.service;


import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.SwapTransaction;
import com.aa.binarb.exception.RetrievePriceException;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dex.DEXService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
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
    private static final String DATABANK_INSTRUMENT_PREFIX = "BINANCE:";

    private final SwapTransactionRepository transactionRepository;
    private final InstrumentRepository instrumentRepository;
    private final BinarbExecutionManager binarbExecutionManager;
    private final PriceRecordsManager priceRecordsManager;
    private final SwapPositionRepository swapPositionRepository;
    private final DEXService DEXService;
    private final DatabankService databankService;

    private final Map<String, String> activePositions = new HashMap<>();
    private final Map<String, Long> lastSignalTimeMap = new HashMap<>();


    @ReloadableValue("${binarb.delay.between.price.requests}")
    private int DELAY_BETWEEN_REQUESTS;

    @Value("${binarb.price.get.asks.only}")
    private boolean ASKS_ONLY;

    @ReloadableValue("${binarb.price.read.bid.minutes}")
    private int READ_BID_MINUTES;

    @Scheduled(fixedDelayString = "${binarb.scheduled.fixed.delay}")
    void process() {
        log.info("Getting prices started");

        List<Instrument> instruments = instrumentRepository.findAll();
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
        PriceRecord priceRecord = buildPriceRecord(instrument);
        SwapPosition activeSwapPosition = getActivePosition(instrument);

        if (activeSwapPosition != null) {
            if (binarbExecutionManager.checkClosePosition(activeSwapPosition, priceRecord)) {
                log.info(String.format("got close condition for %s", instrument.getDatabankInstrument()));
                binarbExecutionManager.closePosition(activeSwapPosition, priceRecord.getPrimaryDexBid());
            }
        } else {
            if (binarbExecutionManager.checkEntryPosition(priceRecord)) {
                log.info(String.format("got signal on %s", instrument.getDatabankInstrument()));
                SwapPosition newPosition = binarbExecutionManager.execute(instrument, priceRecord.getPrimaryDexAsk());
                activePositions.put(instrument.getDatabankInstrument(), newPosition.getId());
                lastSignalTimeMap.put(instrument.getDatabankInstrument(), System.currentTimeMillis());
            }
        }
        priceRecordsManager.save(instrument.getDatabankInstrument(), priceRecord);
    }

    private SwapPosition getActivePosition(Instrument instrument) {
        String databankInstrument = instrument.getDatabankInstrument();
        String positionId = activePositions.get(databankInstrument);
        if (positionId == null) {
            return null;
        }
        SwapPosition swapPosition = swapPositionRepository.getById(positionId);

        if (StringUtils.isEmpty(swapPosition.getExitTransactionId())) { // no ExitTransactionId - it's definitely empty
            return swapPosition;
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

    private PriceRecord buildPriceRecord(Instrument instrument) {
        DatabankQuote databankQuote = databankService.latest(DATABANK_INSTRUMENT_PREFIX + instrument.getDatabankInstrument());

        double primaryDexAskPrice = getPrimaryDexPrice(instrument, true);

        Double primaryDexBidPrice = null;
        if (!ASKS_ONLY) {
            primaryDexBidPrice = getPrimaryDexPrice(instrument, false);
        } else {
            long lastSignalTime = lastSignalTimeMap.getOrDefault(instrument.getDatabankInstrument(), 0L);
            if ((System.currentTimeMillis() - lastSignalTime) / 1000 / 60 < READ_BID_MINUTES) {
                primaryDexBidPrice = getPrimaryDexPrice(instrument, false);
            }
        }

        return PriceRecord.builder()
                .binanceAsk(databankQuote.getAsk())
                .binanceBid(databankQuote.getBid())
                .primaryDexAsk(primaryDexAskPrice)
                .primaryDexBid(primaryDexBidPrice)
                .time(new Date())
                .build();
    }

    private double getPrimaryDexPrice(Instrument instrument, boolean isAskPrice) {
        String primaryDexTokenId = instrument.getPrimaryDexTokenId();
        String priceCurrency = instrument.getDatabankInstrument().endsWith("BNB") ? "BNB" : "BUSD";
        DexPriceResponse dexPriceResponse;
        if (isAskPrice) {
            dexPriceResponse = DEXService.askPrice(primaryDexTokenId, priceCurrency);
        } else {
            dexPriceResponse = DEXService.bidPrice(primaryDexTokenId, priceCurrency);
        }

        if (!dexPriceResponse.getError().equals("0")) {
            throw new RetrievePriceException(String.format("Unable to get price %s for %s. Error:%s, code:%s",
                    isAskPrice ? "ask" : "bid", instrument.getPrimaryDexTokenId(), dexPriceResponse.getReason(), dexPriceResponse.getError()));
        }

        return dexPriceResponse.getPrice();
    }
}
