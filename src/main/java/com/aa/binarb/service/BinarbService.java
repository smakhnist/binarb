package com.aa.binarb.service;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.BinarbRecord;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.service.pancake.dto.PancakeResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class BinarbService {
    private static final String COLLECTION_NAME_PREFIX = "RECORDS_";
    private static final String DATABANK_INSTRUMENT_PREFIX = "BINANCE:";

    private final InstrumentRepository instrumentRepository;
    private final PancakeService pancakeService;
    private final DatabankService databankService;
    private final MongoTemplate mongoTemplate;

    private Map<String, PancakeResponse> pancakeCacheMap;

    @Value("${binarb.delay.between.requests}")
    private int DELAY_BETWEEN_REQUESTS;

    @Scheduled(fixedDelayString = "${binarb.scheduled.fixed.delay}")
    void process() {
        log.info("Getting prices started");

        pancakeCacheMap = new HashMap<>();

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
        PancakeResponse pancakeResponse = getPancakeData(instrument);
        DatabankQuote databankQuote = databankService.latest(DATABANK_INSTRUMENT_PREFIX + instrument.getDatabankInstrument());

        BinarbRecord binarbRecord = BinarbRecord.builder()
                .binanceAsk(databankQuote.getAsk())
                .binanceBid(databankQuote.getBid())
                .pancakeBid(pancakeResponse.getBid_price())
                .pancakeAsk(pancakeResponse.getAsk_price())
                .time(new Date())
                .build();

        String collectionName = COLLECTION_NAME_PREFIX + instrument.getDatabankInstrument();

        mongoTemplate.save(binarbRecord, collectionName);
    }

    private PancakeResponse getPancakeData(Instrument instrument) {
        String databankInstrument = instrument.getDatabankInstrument();
        String pancakeTokenId = instrument.getPancakeTokenId();
        if (!pancakeCacheMap.containsKey(databankInstrument)) {
            String priceCurrency = instrument.getDatabankInstrument().endsWith("BNB") ? "BNB" : "BUSD";
            pancakeCacheMap.put(databankInstrument, pancakeService.price(pancakeTokenId, priceCurrency));
        }
        return pancakeCacheMap.get(databankInstrument);
    }
}
