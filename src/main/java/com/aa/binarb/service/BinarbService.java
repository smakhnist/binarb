package com.aa.binarb.service;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.BinarbRecord;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankCurrentResponse;
import com.aa.binarb.service.pancake.PancakeService;
import com.aa.binarb.service.pancake.dto.PancakeTokenResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Date;
import java.util.List;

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


    @Scheduled(fixedDelayString = "${binarb.scheduled.fixed.delay}")
    void process() {
        log.info("Getting prices started");

        List<Instrument> instruments = instrumentRepository.findAll();
        for (Instrument instrument : instruments) {
            PancakeTokenResponse pancakeTokenResponse = pancakeService.token(instrument.getPancakeTokenId());
            DatabankCurrentResponse databankCurrentResponse = databankService.current(DATABANK_INSTRUMENT_PREFIX + instrument.getDatabankInstrument());

            double pancakePrice = instrument.getDatabankInstrument().endsWith("BNB") ? pancakeTokenResponse.getData().getPrice_BNB() : pancakeTokenResponse.getData().getPrice();

            BinarbRecord binarbRecord = BinarbRecord.builder()
                    .binanceAsk(databankCurrentResponse.getQuote().getAsk())
                    .binanceBid(databankCurrentResponse.getQuote().getBid())
                    .pancakePrice(pancakePrice)
                    .time(new Date())
                    .build();

            String collectionName = COLLECTION_NAME_PREFIX + instrument.getDatabankInstrument();

            mongoTemplate.save(binarbRecord, collectionName);
        }
        log.info("Getting prices ended");
    }
}
