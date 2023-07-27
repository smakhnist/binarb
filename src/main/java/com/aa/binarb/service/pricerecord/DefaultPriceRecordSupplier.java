package com.aa.binarb.service.pricerecord;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.ThreadUtil;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class DefaultPriceRecordSupplier implements PriceRecordSupplier {
    private static final int DEX_PRICES_MAX_DIFF_SECONDS = 10;
    @ReloadableValue("#{${binarb.trading.tradesize}}")
    private Map<String, Number> TRADESIZE;
    @ReloadableValue("#{${binarb.amount.multipliers}}")
    private List<Number> AMOUNT_MULTIPLIERS;
    @ReloadableValue("${binarb.trading.control.tradesize.multiplier.for.skip.signal}")
    private Double CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL;
    @ReloadableValue("${binarb.price.record.pool.size}")
    private int PRICE_RECORD_POOL_SIZE;

    private final DatabankService databankService;
    private final DexRTService dexRTService;
    private final HealthMonitor healthMonitor;
    private final Environment environment;

    private StrategyType strategyType;

    private final Map<String, Instrument> instruments = new HashMap<>();
    private final Map<String, List<Instrument>> pairToInstruments = new HashMap<>(); // pairName -> instruments from multiple DEXs

    private Map<String, ThreadPoolExecutor> instrumentToExecutor;


    private IFeedListener feedListener;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    public PriceRecord buildPriceRecord(Instrument instrument) {
        DexOfferRT priceResponse = dexRTService.getLastPrice(instrument.getPair());
        DatabankQuote databankQuote = databankService.lastQuote(instrument.getPair());


        return priceResponse != null ? buildPriceRecord(priceResponse, databankQuote, false) : null;
    }

    private PriceRecord buildPriceRecord(DexOfferRT priceResponse, DatabankQuote databankQuote, boolean isPrimaryUpdate) {
        return PriceRecord.builder()
                .primaryDexOfferRT(priceResponse)
                .isPrimaryUpdate(isPrimaryUpdate)
                .benchmarkQuote(databankQuote)
                .createdDate(NtpDateProvider.getAsDate())
                .benchmarkDate(databankQuote != null ? new Date(databankQuote.getTime()) : null)
                .dexOfferDate(new Date(priceResponse.getTime()))
                .build();
    }

    private void onDatabankPriceUpdate(String pair, DatabankQuote databankQuote) {
        if (feedListener != null) {
            List<Instrument> instruments = pairToInstruments.get(pair);
            if (!CollectionUtils.isEmpty(instruments)) { // list can be null. check is mandatory.
                for (Instrument instrument : instruments) {
                    DexOfferRT offerToPriceResponse = dexRTService.getLastPrice(instrument.getPair());
                    if (offerToPriceResponse != null) {
                        PriceRecord priceRecord = buildPriceRecord(offerToPriceResponse, databankQuote, false);
                        if (priceRecord != null) {
                            feedEvent(instrument, priceRecord);
                        }
                    }
                }
            }
        }
    }

    private void feedEvent(Instrument instrument, PriceRecord priceRecord) {
        long diffSeconds = (NtpDateProvider.getAsLong() - priceRecord.getDexOfferDate().getTime()) / 1000;
        healthMonitor.getDexRTPricesDiffSeconds().add(diffSeconds);
        if (diffSeconds < DEX_PRICES_MAX_DIFF_SECONDS) {
            ThreadPoolExecutor executor = instrumentToExecutor.get(instrument.getPair());
            executor.execute(() -> {
                try {
                    feedListener.onPriceRecord(instrument, priceRecord);
                } catch (Exception e) {
                    log.error("Failed process price", e);
                }
            });
        }
    }

    private void onDexPriceUpdate(String pair, DexOfferRT priceResponse) {
        if (feedListener != null) {
            Instrument instrument = instruments.get(pair);
            DatabankQuote databankQuote = databankService.lastQuote(pair);
            PriceRecord priceRecord = buildPriceRecord(priceResponse, databankQuote, true);
            feedEvent(instrument, priceRecord);
        }
    }

    @Override
    public void start(List<Instrument> instrumentsList) {
        List<Double> actualAmountMultipliers = new ArrayList<>();
        if (CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL != null) {
            if (CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL <= 1) {
                throw new IllegalArgumentException(String.format("CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL must be grather than 1. Current value:%s", CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL));
            }
            actualAmountMultipliers.add(CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL);
        }

        actualAmountMultipliers.addAll(CollectionUtils.isEmpty(AMOUNT_MULTIPLIERS) ?
                new ArrayList<>(List.of(1.0)) :
                AMOUNT_MULTIPLIERS.stream().map(Number::doubleValue).sorted(Comparator.reverseOrder()).collect(Collectors.toList()));

        for (Instrument instr : instrumentsList) {
            instruments.put(instr.getPair(), instr);
            pairToInstruments.putIfAbsent(instr.getPair(), new ArrayList<>());
            pairToInstruments.get(instr.getPair()).add(instr);
        }

        instrumentToExecutor = new HashMap<>();

        // initializing Executors for quotes processing
        int executorsAmount = Math.min(instrumentsList.size(), PRICE_RECORD_POOL_SIZE);
        List<ThreadPoolExecutor> executors = IntStream.range(0, executorsAmount).mapToObj(i -> ThreadUtil.newSingleThreadExecutorExposed()).collect(Collectors.toList());
        // we sort to make sure we assign pairs with same base coin XYZ towards diff Executor for better multitasking and performance
        instrumentsList.sort(Comparator.comparing(Instrument::getPair));
        int i = 0;
        while (i < instrumentsList.size()) {
            Instrument instrument = instrumentsList.get(i);
            ThreadPoolExecutor executor = executors.get(i % executorsAmount);
            instrumentToExecutor.put(instrument.getPair(), executor);
            ++i;
        }

        strategyType = StrategyType.getStrategyType(environment);

        if (!strategyType.equals(StrategyType.DEX_ARBITRAGE)) {
            databankService.subscribe(this::onDatabankPriceUpdate);
        }
        dexRTService.subscribe(actualAmountMultipliers, TRADESIZE, this::onDexPriceUpdate);

        isRunning.set(true);
    }

    @Override
    public void stop() {
        isRunning.set(false);
        dexRTService.stop();
        if (!strategyType.equals(StrategyType.DEX_ARBITRAGE)) {
            databankService.stop();
        }
        feedListener = null;
        instruments.clear();
        healthMonitor.reset();
    }

    public boolean isRunning() {
        return isRunning.get();
    }

    @Override
    public void addFeedListener(IFeedListener feedListener) {
        if (this.feedListener != null){
            throw new IllegalStateException("Supplier designed to support a single feedListener object");
        }
        this.feedListener = feedListener;
    }
}
