package com.aa.binarb.service.pricerecord;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dexserver.DexPriceService;
import com.aa.binarb.service.util.InstrumentUtil;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Conditional(StrategyType.SPREAD_HUNT_OR_BINANCE_EXIT_PRICE_RECORD_SUPPLIER.class)
public class DexVsBinancePriceRecordSupplier implements PriceRecordSupplier {
    private static final String DATABANK_INSTRUMENT_PREFIX = "BINANCE:";
    private static final String DEX_PRICE_CLIENT_ID = "spread_hunt_" + System.currentTimeMillis();

    @Value("${binarb.price.get.asks.only}")
    private boolean ASKS_ONLY;

    @ReloadableValue("${binarb.price.read.bid.minutes}")
    private int READ_BID_MINUTES;

    @Value("#{${binarb.price.amounts}}") // not @ReloadableValue. Restart of engine is mandatory!
    protected Map<String, Number> AMOUNTS;

    private final DatabankService databankService;
    private final DexPriceService dexPriceService;

    public PriceRecord buildPriceRecord(Instrument instrument, Long lastSignalTime) {
        String pairName = instrument.getPair();
        DatabankQuote databankQuote = databankService.lastQuote(pairName);

        String quoteCurrency = instrument.getQuoteCurrency();
        double amount = InstrumentUtil.getAmount(instrument, AMOUNTS);

        DexPriceResponse primaryDexAskPrice = dexPriceService.getAskPrice(instrument.getPrimaryDexTokenId(), quoteCurrency, amount);
        DexPriceResponse primaryDexBidPrice = dexPriceService.getBidPrice(instrument.getPrimaryDexTokenId(), quoteCurrency, amount);

        long minutesAfterSignal = (System.currentTimeMillis() - Optional.ofNullable(lastSignalTime).orElse(0L)) / 1000 / 60;

        return PriceRecord.builder()
                .instrument(pairName)
                .benchmarkAsk(databankQuote.getAsk())
                .benchmarkBid(databankQuote.getBid())
                .benchmarkAskSize(databankQuote.getAskSize())
                .benchmarkBidSize(databankQuote.getBidSize())
                .benchmarkTime(databankQuote.getTime())
                .primaryDexAsk(primaryDexAskPrice.getPrice())
                .primaryDexBid(primaryDexBidPrice.getPrice())
                .primaryDexAskSize(amount)
                .primaryDexBidSize(amount)
                .primaryDexAskTime(primaryDexAskPrice.getApiResponseTime())
                .primaryDexBidTime(primaryDexBidPrice.getApiResponseTime())
                .createdDate(new Date())
                .requestPrimaryDexAskTime(primaryDexAskPrice.getRequestTime())
                .requestPrimaryDexBidTime(primaryDexBidPrice.getRequestTime())
                .build();
    }

    @Override
    public void start(List<Instrument> instruments) {

    }

    @Override
    public void stop() {

    }

    @Override
    public void onEntrySignal(PriceRecord priceRecord, Instrument instrument) {
    }
}
