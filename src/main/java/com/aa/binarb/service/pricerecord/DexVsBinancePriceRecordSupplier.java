package com.aa.binarb.service.pricerecord;

import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.exception.RetrievePriceException;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dexserver.DexPriceServerImpl;
import com.aa.binarb.service.dexserver.RequestType;
import com.aa.binarb.service.dexserver.api.Pair;
import com.aa.binarb.service.dexserver.api.SubscribedCallback;
import com.aa.binarb.service.support.HealthMonitor;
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
    private static final String DEX_PRICE_CLIENT_ID = "spread_hunt";

    @Value("${binarb.price.get.asks.only}")
    private boolean ASKS_ONLY;

    @ReloadableValue("${binarb.price.read.bid.minutes}")
    private int READ_BID_MINUTES;

    @ReloadableValue("#{${binarb.price.amounts}}")
    protected Map<String, Number> AMOUNTS;

    private final DexPriceServerImpl dexPriceServer;
    private final DatabankService databankService;
    private final HealthMonitor healthMonitor;

    private final Set<Pair> subscribedBids = new HashSet<>();
    private final Set<Pair> subscribedAsks = new HashSet<>();

    public PriceRecord buildPriceRecord(Instrument instrument, Long lastSignalTime) {
        String pairName = instrument.getPair();
        DatabankQuote databankQuote = databankService.latest(DATABANK_INSTRUMENT_PREFIX + pairName);

        String priceCurrency = instrument.getQuoteCurrency();
        double amount = getCurrencyAmount(priceCurrency);

        double primaryDexAskPrice = getPrimaryDexPrice(instrument, true, priceCurrency, amount, !isSubscribed(instrument, true));

        Double primaryDexBidPrice = null;
        if (isSubscribed(instrument, false)) {
            primaryDexBidPrice = getPrimaryDexPrice(instrument, false, priceCurrency, amount, false);
        }

        long minutesAfterSignal = (System.currentTimeMillis() - Optional.ofNullable(lastSignalTime).orElse(0L)) / 1000 / 60;

        if (ASKS_ONLY && isSubscribed(instrument, false) && minutesAfterSignal > READ_BID_MINUTES) {
            unsubscribeInstrumentsBids(Collections.singletonList(instrument));
        }

        return PriceRecord.builder()
                .instrument(pairName)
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
    public void start(List<Instrument> instruments) {
        Semaphore semaphore = new Semaphore(0);
        subscribeInstrumentsAsks(instruments, semaphore::release);
        semaphore.acquireUninterruptibly();

        if (!ASKS_ONLY) {
            semaphore = new Semaphore(0);
            subscribeInstrumentsBids(instruments, semaphore::release);
            semaphore.acquireUninterruptibly();
        }
    }

    @Override
    public void stop() {
        dexPriceServer.unsubscribeAll(DEX_PRICE_CLIENT_ID);
        subscribedAsks.clear();
        subscribedBids.clear();
    }

    @Override
    public void onEntrySignal(PriceRecord priceRecord, Instrument instrument) {
        if (!isSubscribed(instrument, false)) {
            String priceCurrency = instrument.getQuoteCurrency();
            double amount = getCurrencyAmount(priceCurrency);
            priceRecord.setPrimaryDexBid(getPrimaryDexPrice(instrument, false, priceCurrency, amount, true));
            priceRecord.setPrimaryDexBidSize(amount);

            subscribeInstrumentsBids(Collections.singletonList(instrument), null);
        }
    }

    @Override
    public void unsubscribeInstruments(List<Instrument> instruments) {
        unsubscribeInstrumentsAsks(instruments);
        unsubscribeInstrumentsBids(instruments);
    }

    private void unsubscribeInstrumentsBids(List<Instrument> instruments) {
        List<Pair> pairs = instruments.stream().map(this::instrumentToPair).collect(Collectors.toList());
        dexPriceServer.unsubscribe(DEX_PRICE_CLIENT_ID, pairs, RequestType.BID);
        for (Pair pair : pairs) {
            subscribedBids.remove(pair);
        }
    }

    private void unsubscribeInstrumentsAsks(List<Instrument> instruments) {
        List<Pair> pairs = instruments.stream().map(this::instrumentToPair).collect(Collectors.toList());
        dexPriceServer.unsubscribe(DEX_PRICE_CLIENT_ID, pairs, RequestType.ASK);
        for (Pair pair : pairs) {
            subscribedAsks.remove(pair);
        }
    }

    @Override
    public void subscribeInstruments(List<Instrument> instruments) {
        subscribeInstrumentsAsks(instruments, null);
        if (!ASKS_ONLY) {
            subscribeInstrumentsBids(instruments, null);
        }
    }

    private void subscribeInstrumentsBids(List<Instrument> instruments, Runnable onSubscribe) {
        List<Pair> pairs = instruments.stream().map(this::instrumentToPair).collect(Collectors.toList());
        SubscribedCallback subscribedCallback = subscribed -> {
            subscribedBids.addAll(subscribed);
            if (onSubscribe != null) {
                onSubscribe.run();
            }
        };
        dexPriceServer.subscribe(DEX_PRICE_CLIENT_ID, pairs, RequestType.BID, subscribedCallback);
    }

    private void subscribeInstrumentsAsks(List<Instrument> instruments, Runnable onSubscribe) {
        List<Pair> pairs = instruments.stream().map(this::instrumentToPair).collect(Collectors.toList());
        SubscribedCallback subscribedCallback = subscribed -> {
            subscribedAsks.addAll(subscribed);
            if (onSubscribe != null) {
                onSubscribe.run();
            }
        };
        dexPriceServer.subscribe(DEX_PRICE_CLIENT_ID, pairs, RequestType.ASK, subscribedCallback);
    }


    private boolean isSubscribed(Instrument instrument, boolean isAsk) {
        return isAsk ? subscribedAsks.contains(instrumentToPair(instrument)) : subscribedBids.contains(instrumentToPair(instrument));
    }

    private Pair instrumentToPair(Instrument instrument) {
        return new Pair(instrument.getPair(), instrument.getPrimaryDexTokenId(), instrument.getQuoteCurrency(), getCurrencyAmount(instrument.getQuoteCurrency()));
    }

    private double getPrimaryDexPrice(Instrument instrument, boolean isAskPrice, String priceCurrency, double amount, boolean directly) {
        String primaryDexTokenId = instrument.getPrimaryDexTokenId();
        DexPriceResponse dexPriceResponse;
        if (isAskPrice) {
            dexPriceResponse = dexPriceServer.askPrice(instrument.getPair(), primaryDexTokenId, priceCurrency, amount, directly);
        } else {
            dexPriceResponse = dexPriceServer.bidPrice(instrument.getPair(), primaryDexTokenId, priceCurrency, amount, directly);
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
