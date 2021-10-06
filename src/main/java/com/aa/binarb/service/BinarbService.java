package com.aa.binarb.service;


import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.exception.RetrievePriceException;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.service.pancake.dto.PancakePriceResponse;
import com.aa.binarb.service.swap.BinarbExecutionManager;
import com.aa.binarb.spring.ReloadableValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbService {
    private static final String DATABANK_INSTRUMENT_PREFIX = "BINANCE:";
    private static final String COLLECTION_NAME_PREFIX = "RECORDS_";

    private final InstrumentRepository instrumentRepository;
    private final BinarbExecutionManager binarbExecutionManager;
    private final PriceRecordsManager priceRecordsManager;
    private final PancakeService pancakeService;
    private final DatabankService databankService;

    private Map<String, Long> lastSignalTimeMap;

    @ReloadableValue("${binarb.delay.between.price.requests}")
    private int DELAY_BETWEEN_REQUESTS;

    @Value("${binarb.price.get.asks.only}")
    private boolean ASKS_ONLY;

    @ReloadableValue("${binarb.entry.diff.ask.percent}")
    private double DIFF_ASKS_PERCENT;

    @ReloadableValue("${binarb.price.read.bid.minutes}")
    private int READ_BID_MINUTES;

    @PostConstruct
    private void postConstruct() {
        lastSignalTimeMap = new HashMap<>();
    }


    @Scheduled(fixedDelayString = "${binarb.scheduled.fixed.delay}")
    void process() {
        log.info("Getting prices started");

        List<Instrument> instruments = instrumentRepository.findAll();
        for (Instrument instrument : instruments) {
            try {
                processInstrument(instrument);
                Thread.sleep(DELAY_BETWEEN_REQUESTS);
            }catch (Exception e) {
                log.error(String.format("Exception during process instrument %s", instrument.getDatabankInstrument()), e);
            }

        }
        log.info("Getting prices ended");
    }

    private void processInstrument(Instrument instrument) {
        DatabankQuote databankQuote = databankService.latest(DATABANK_INSTRUMENT_PREFIX + instrument.getDatabankInstrument());

        double pancakeAskPrice = getPancakePrice(instrument, true);
        // check signal
        if (isSignal(databankQuote.getAsk(), pancakeAskPrice)) {
            log.info(String.format("got signal on %s", instrument.getDatabankInstrument()));
            // entry
            binarbExecutionManager.execute(instrument, pancakeAskPrice);

            lastSignalTimeMap.put(instrument.getDatabankInstrument(), System.currentTimeMillis());
        }


        Double pancakeBidPrice = null;
        if (!ASKS_ONLY) {
            pancakeBidPrice = getPancakePrice(instrument, false);
        }else {
            long lastSignalTime = lastSignalTimeMap.getOrDefault(instrument.getDatabankInstrument(), 0L);
            if ((System.currentTimeMillis() - lastSignalTime) / 1000 / 60 < READ_BID_MINUTES) {
                pancakeBidPrice = getPancakePrice(instrument, false);
            }
        }


        PriceRecord priceRecord = PriceRecord.builder()
                .binanceAsk(databankQuote.getAsk())
                .binanceBid(databankQuote.getBid())
                .pancakeAsk(pancakeAskPrice)
                .pancakeBid(pancakeBidPrice)
                .time(new Date())
                .build();

        String collectionName = COLLECTION_NAME_PREFIX + instrument.getDatabankInstrument();

        priceRecordsManager.save(instrument.getDatabankInstrument(), priceRecord);
    }

    private boolean isSignal(double databankAsk, double pancakeAsk) {
        double diffPercent = 100 * (databankAsk - pancakeAsk) / databankAsk;
        return diffPercent > DIFF_ASKS_PERCENT;
    }

    private double getPancakePrice(Instrument instrument, boolean isAskPrice) {
        String pancakeTokenId = instrument.getPancakeTokenId();
        String priceCurrency = instrument.getDatabankInstrument().endsWith("BNB") ? "BNB" : "BUSD";
        PancakePriceResponse pancakePriceResponse;
        if (isAskPrice) {
            pancakePriceResponse = pancakeService.askPrice(pancakeTokenId, priceCurrency);
        }else {
            pancakePriceResponse = pancakeService.bidPrice(pancakeTokenId, priceCurrency);
        }

        if (!pancakePriceResponse.getError().equals("0")) {
            throw new RetrievePriceException(String.format("Unable to get price %s for %s. Error:%s, code:%s",
                    isAskPrice ? "ask" : "bid", instrument.getPancakeTokenId(),  pancakePriceResponse.getReason(), pancakePriceResponse.getError()));
        }

        return pancakePriceResponse.getPrice();
    }
}
