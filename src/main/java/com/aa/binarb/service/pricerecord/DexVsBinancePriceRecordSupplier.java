package com.aa.binarb.service.pricerecord;

import java.util.Date;
import java.util.Map;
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

    @ReloadableValue("#{${binarb.price.amounts}}")
    protected Map<String, Number> AMOUNTS;

    private final DEXPriceService dexPriceService;
    private final DatabankService databankService;

    public PriceRecord buildPriceRecord(Instrument instrument, Long lastSignalTime) {
        String pair = instrument.getPair();
        DatabankQuote databankQuote = databankService.latest(DATABANK_INSTRUMENT_PREFIX + pair);

        String priceCurrency = instrument.getQuoteCurrency();
        double amount = getCurrencyAmount(priceCurrency);

        double primaryDexAskPrice = getPrimaryDexPrice(instrument, true, priceCurrency, amount);

        Double primaryDexBidPrice = null;
        if (!ASKS_ONLY) {
            primaryDexBidPrice = getPrimaryDexPrice(instrument, false, priceCurrency, amount);
        } else {
            if ((System.currentTimeMillis() - Optional.ofNullable(lastSignalTime).orElse(0L)) / 1000 / 60 < READ_BID_MINUTES) {
                primaryDexBidPrice = getPrimaryDexPrice(instrument, false, priceCurrency, amount);
            }
        }

        return PriceRecord.builder()
                .instrument(pair)
                .benchmarkAsk(databankQuote.getAsk())
                .benchmarkBid(databankQuote.getBid())
                .benchmarkAskSize(databankQuote.getAskSize())
                .benchmarkBidSize(databankQuote.getBidSize())
                .primaryDexAsk(primaryDexAskPrice)
                .primaryDexBid(primaryDexBidPrice)
                .primaryDexAskSize(amount)
                .primaryDexBidSize(primaryDexBidPrice != null ? amount : null)
                .primaryDexTime(new Date())
                .benchmarkTime(databankQuote.getTime())
                .build();
    }

    @Override
    public void adjustOnEntrySignal(PriceRecord priceRecord, Instrument instrument) {
        if (ASKS_ONLY && priceRecord.getPrimaryDexBid() == null) {
            String priceCurrency = instrument.getQuoteCurrency();
            double amount = getCurrencyAmount(priceCurrency);
            DexPriceResponse dexPriceResponse = dexPriceService.bidPrice(instrument.getPrimaryDexTokenId(), priceCurrency, amount);
            priceRecord.setPrimaryDexBid(dexPriceResponse.getPrice());
            priceRecord.setPrimaryDexBidSize(amount);
        }
    }

    private double getPrimaryDexPrice(Instrument instrument, boolean isAskPrice, String priceCurrency, double amount) {
        String primaryDexTokenId = instrument.getPrimaryDexTokenId();
        DexPriceResponse dexPriceResponse;
        if (isAskPrice) {
            dexPriceResponse = dexPriceService.askPrice(primaryDexTokenId, priceCurrency, amount);
        } else {
            dexPriceResponse = dexPriceService.bidPrice(primaryDexTokenId, priceCurrency, amount);
        }

        if (!dexPriceResponse.getError().equals("0")) {
            throw new RetrievePriceException(String.format("Unable to get price %s for %s. Error:%s, code:%s",
                    isAskPrice ? "ask" : "bid", instrument.getPrimaryDexTokenId(), dexPriceResponse.getReason(), dexPriceResponse.getError()));
        }
        return dexPriceResponse.getPrice();
    }

    private double getCurrencyAmount(String currency) {
        Number amount = AMOUNTS.get(currency);
        if (amount == null) {
            throw new RuntimeException(String.format("Unable to get amount for %s", currency));
        }
        return amount.doubleValue();
    }
}
