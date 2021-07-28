package com.aa.binarb.service;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.BinarbRecord;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.service.pancake.dto.PancakeTokenResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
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
    private static final String COLLECTION_NAME_PREFIX = "RECORDS_";
    private static final String DATABANK_INSTRUMENT_PREFIX = "BINANCE:";

    private final InstrumentRepository instrumentRepository;
    private final PancakeService pancakeService;
    private final DatabankService databankService;
    private final MongoTemplate mongoTemplate;

    private Map<String, PancakeTokenResponse> pancakeCacheMap;

    @Scheduled(fixedDelayString = "${binarb.scheduled.fixed.delay}")
    void process() {
        log.info("Getting prices started");

        pancakeCacheMap = new HashMap<>();

        List<Instrument> instruments = instrumentRepository.findAll();
        for (Instrument instrument : instruments) {
            try {
                processInstrument(instrument);
            }catch (Exception e) {
                log.error(String.format("Exception during process instrument %s", instrument.getDatabankInstrument()), e);
            }

        }
        log.info("Getting prices ended");
    }

    private void processInstrument(Instrument instrument) {
        PancakeTokenResponse pancakeTokenResponse = getPancakeData(instrument);
        DatabankQuote databankQuote = databankService.latest(DATABANK_INSTRUMENT_PREFIX + instrument.getDatabankInstrument());

        double pancakePrice = instrument.getDatabankInstrument().endsWith("BNB") ? pancakeTokenResponse.getData().getPrice_BNB() : pancakeTokenResponse.getData().getPrice();

        BinarbRecord binarbRecord = BinarbRecord.builder()
                .binanceAsk(databankQuote.getAsk())
                .binanceBid(databankQuote.getBid())
                .pancakePrice(pancakePrice)
                .time(new Date())
                .build();

        String collectionName = COLLECTION_NAME_PREFIX + instrument.getDatabankInstrument();

        mongoTemplate.save(binarbRecord, collectionName);
    }

    private PancakeTokenResponse getPancakeData(Instrument instrument) {
        String databankInstrument = instrument.getDatabankInstrument();
        String pancakeTokenId = instrument.getPancakeTokenId();
        if (!pancakeCacheMap.containsKey(databankInstrument)) {
            pancakeCacheMap.put(databankInstrument, pancakeService.token(pancakeTokenId));
        }
        return pancakeCacheMap.get(databankInstrument);
    }
}
