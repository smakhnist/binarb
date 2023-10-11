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

import com.aa.binarb.domain.Exchange;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.priceaggregator.PriceAggregatorService;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.ThreadUtil;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class DefaultPriceRecordSupplier implements PriceRecordSupplier {
    private static final int DEX_PRICES_MAX_DIFF_SECONDS = 30;
    private static final int BENCHMARK_PRICES_MAX_DIFF_SECONDS = 180;
    @ReloadableValue("#{${binarb.trading.tradesize}}")
    private Map<String, Number> TRADESIZE;
    @ReloadableValue("#{${binarb.amount.multipliers}}")
    private List<Number> AMOUNT_MULTIPLIERS;
    @ReloadableValue("${binarb.trading.control.tradesize.multiplier.for.skip.signal}")
    private Double CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL;
    @ReloadableValue("${binarb.price.record.pool.size}")
    private int PRICE_RECORD_POOL_SIZE;

    private final PriceAggregatorService priceAggregatorService;
    private final DexRTService dexRTService;
    private final HealthMonitor healthMonitor;
    private final Environment environment;

    private List<StrategyType> strategyTypes;

    private final Map<String, Instrument> instruments = new HashMap<>();
    private final Map<String, List<Instrument>> pairToInstruments = new HashMap<>(); // pairName -> instruments from multiple DEXs

    private Map<String, ThreadPoolExecutor> instrumentToExecutor;


    private IFeedListener feedListener;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    public PriceRecord buildPriceRecord(Instrument instrument) {
        DexOfferRT priceResponse = dexRTService.getLastPrice(instrument.getPair());
        Map<Exchange, PriceQuote> databankQuotes = priceAggregatorService.lastQuotes(instrument.getPair());

        return priceResponse != null ? buildPriceRecord(priceResponse, databankQuotes, false) : null;
    }

    private PriceRecord buildPriceRecord(DexOfferRT priceResponse, Map<Exchange, PriceQuote> databankQuotes, boolean isPrimaryUpdate) {
        return PriceRecord.builder()
                .primaryDexOfferRT(priceResponse)
                .isPrimaryUpdate(isPrimaryUpdate)
                .benchmarkQuotes(databankQuotes)
                .createdDate(NtpDateProvider.getAsDate())
                .benchmarkDate(!CollectionUtils.isEmpty(databankQuotes) ? new Date(((PriceQuote)databankQuotes.values().toArray()[0]).getTime()) : null)
                .dexOfferDate(new Date(priceResponse.getTime()))
                .build();
    }

    private void onPriceAggregatorServiceUpdate(String pair, Exchange exchange, PriceQuote databankQuote) {
        if (feedListener != null) {
            List<Instrument> instruments = pairToInstruments.get(pair);
            if (!CollectionUtils.isEmpty(instruments)) { // list can be null. check is mandatory.
                for (Instrument instrument : instruments) {
                    DexOfferRT offerToPriceResponse = dexRTService.getLastPrice(instrument.getPair());
                    if (offerToPriceResponse != null) {
                        Map<Exchange, PriceQuote> databankQuotesMap = new HashMap<>();
                        databankQuotesMap.put(exchange, databankQuote);
                        PriceRecord priceRecord = buildPriceRecord(offerToPriceResponse, databankQuotesMap, false);
                        if (priceRecord != null) {
                            feedEvent(instrument, priceRecord);
                        }
                    }
                }
            }
        }
    }

    private void feedEvent(Instrument instrument, PriceRecord priceRecord) {
        long dexDiffSeconds = priceRecord.getDexOfferDate() != null ? (NtpDateProvider.getAsLong() - priceRecord.getDexOfferDate().getTime()) / 1000 : 0;

        long benchmarkDiffSeconds = priceRecord.getBenchmarkDate() != null ? (NtpDateProvider.getAsLong() - priceRecord.getBenchmarkDate().getTime()) / 1000 : 0;

        healthMonitor.getDexRTPricesDiffSeconds().add(dexDiffSeconds);

        if (dexDiffSeconds < DEX_PRICES_MAX_DIFF_SECONDS && benchmarkDiffSeconds < BENCHMARK_PRICES_MAX_DIFF_SECONDS) {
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
            Map<Exchange, PriceQuote> databankQuotes = priceAggregatorService.lastQuotes(pair);
            PriceRecord priceRecord = buildPriceRecord(priceResponse, databankQuotes, true);
            feedEvent(instrument, priceRecord);
        }
    }

    @Override
    public void start(List<Instrument> instrumentsList) {
        List<Double> actualAmountMultipliers = new ArrayList<>();
        if (CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL != null && CONTROL_AMOUNT_MULTIPLIER_FOR_SKIP_SIGNAL > 0) {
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

        strategyTypes = StrategyType.getStrategyTypes(environment);

        if (!(strategyTypes.contains(StrategyType.DEX_ARBITRAGE) && strategyTypes.size() == 1)) {
            priceAggregatorService.subscribe(this::onPriceAggregatorServiceUpdate);
        }
        dexRTService.subscribe(actualAmountMultipliers, TRADESIZE, this::onDexPriceUpdate);

        isRunning.set(true);
    }

    @Override
    public void stop() {
        isRunning.set(false);
        dexRTService.stop();
        if (!(strategyTypes.contains(StrategyType.DEX_ARBITRAGE) && strategyTypes.size() == 1)) {
            priceAggregatorService.stop();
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
