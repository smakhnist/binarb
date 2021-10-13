package com.aa.binarb.service.pricerecord;

import java.util.Date;
import java.util.Optional;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.exception.RetrievePriceException;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dex.DEXPriceService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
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

    @Value("${binarb.price.get.asks.only}")
    private boolean ASKS_ONLY;

    @ReloadableValue("${binarb.price.read.bid.minutes}")
    private int READ_BID_MINUTES;

    private final DEXPriceService dexPriceService;
    private final DatabankService databankService;

    public PriceRecord buildPriceRecord(Instrument instrument, Long lastSignalTime) {
        String pair = instrument.getDatabankInstrument();
        DatabankQuote databankQuote = databankService.latest(DATABANK_INSTRUMENT_PREFIX + pair);

        double primaryDexAskPrice = getPrimaryDexPrice(instrument, true);

        Double primaryDexBidPrice = null;
        if (!ASKS_ONLY) {
            primaryDexBidPrice = getPrimaryDexPrice(instrument, false);
        } else {
            if ((System.currentTimeMillis() - Optional.ofNullable(lastSignalTime).orElse(0L)) / 1000 / 60 < READ_BID_MINUTES) {
                primaryDexBidPrice = getPrimaryDexPrice(instrument, false);
            }
        }

        return PriceRecord.builder()
                .instrument(pair)
                .benchmarkAsk(databankQuote.getAsk())
                .benchmarkBid(databankQuote.getBid())
                .primaryDexAsk(primaryDexAskPrice)
                .primaryDexBid(primaryDexBidPrice)
                .primaryDexTime(new Date())
                .benchmarkTime(databankQuote.getTime())
                .build();
    }

    private double getPrimaryDexPrice(Instrument instrument, boolean isAskPrice) {
        String primaryDexTokenId = instrument.getPrimaryDexTokenId();
        String priceCurrency = instrument.getDatabankInstrument().endsWith("BNB") ? "BNB" : "BUSD";
        DexPriceResponse dexPriceResponse;
        if (isAskPrice) {
            dexPriceResponse = dexPriceService.askPrice(primaryDexTokenId, priceCurrency);
        } else {
            dexPriceResponse = dexPriceService.bidPrice(primaryDexTokenId, priceCurrency);
        }

        if (!dexPriceResponse.getError().equals("0")) {
            throw new RetrievePriceException(String.format("Unable to get price %s for %s. Error:%s, code:%s",
                    isAskPrice ? "ask" : "bid", instrument.getPrimaryDexTokenId(), dexPriceResponse.getReason(), dexPriceResponse.getError()));
        }

        return dexPriceResponse.getPrice();
    }
}
