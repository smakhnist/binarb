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

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.dexrt.api.message.DexOfferRT;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.ThreadUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class DefaultPriceRecordSupplier implements PriceRecordSupplier {

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;

    @ReloadableValue("#{${binarb.amount.multipliers}}")
    private List<Number> AMOUNT_MULTIPLIERS;

    @ReloadableValue("${binarb.price.record.pool.size}")
    private int PRICE_RECORD_POOL_SIZE;

    private final DexRTService dexRTService;
    private final HealthMonitor healthMonitor;

    private final Map<InstrumentKey, Instrument> instruments = new HashMap<>();
    private final Map<String, List<Instrument>> pairToInstruments = new HashMap<>(); // pairName -> instruments from multiple DEXs

    private Map<String, ThreadPoolExecutor> instrumentToExecutor;


    private IFeedListener feedListener;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    public PriceRecord buildPriceRecord(Instrument instrument, double quoteCurrencySize) {
        DexOfferRT priceResponse = dexRTService.getLastPrice(instrument.getKey(), quoteCurrencySize);

        return buildPriceRecord(priceResponse);
    }

    private PriceRecord buildPriceRecord(DexOfferRT priceResponse) {
        if (priceResponse == null) {
            return null;
        }

        PriceRecord.PriceRecordBuilder builder = PriceRecord.builder()
                .instrument(priceResponse.getPair())
                .dexInfo(DexInfo.valueOf(priceResponse.getDex()))
                .primaryDexRTDepartureTime(new Date(priceResponse.getDepartureTime()))
                .primaryDexBid(priceResponse.getBid())
                .primaryDexAsk(priceResponse.getAsk())
                .primaryDexBidSize(priceResponse.getAmount())
                .primaryDexAskSize(priceResponse.getAmount())
                .primaryDexBidPath(priceResponse.getBidPath())
                .primaryDexAskPath(priceResponse.getAskPath())
                .primaryDexBidPairs(null) // todo
                .primaryDexAskPairs(null) // todo
                .primaryDexTime(new Date(priceResponse.getTime()))
                .primaryDexLatestChangeBlockNumber(priceResponse.getLatestChangeBlockNumber());


        if (priceResponse.getBenchmarkQuote() != null){
            DatabankQuote databankQuote = priceResponse.getBenchmarkQuote();
            builder.benchmarkBid(databankQuote.getBid())
                    .benchmarkAsk(databankQuote.getAsk())
                    .benchmarkBidSize(databankQuote.getBidSize())
                    .benchmarkAskSize(databankQuote.getAskSize())
                    .benchmarkTime(new Date(databankQuote.getTime()))
                    .benchmarkLocalTime(new Date(databankQuote.getLocalTime()));
        }

        return builder.createdDate(NtpDateProvider.getAsDate())
                .build();
    }

    private void feedEvent(Instrument instrument, PriceRecord priceRecord, double multiplier) {
        ThreadPoolExecutor executor = instrumentToExecutor.get(instrument.getPair());
        executor.execute(() -> {
            try {
                feedListener.onPriceRecord(instrument, priceRecord, multiplier);
            } catch (Exception e) {
                log.error("Failed process price", e);
            }
        });
    }

    private void onDexPriceUpdate(InstrumentKey instrumentKey, DexOfferRT priceResponse) {
        if (priceResponse != null) {
            PriceRecord priceRecord = buildPriceRecord(priceResponse);
            if (priceRecord != null) {
                priceRecord.setIsPrimaryUpdate(true);

                if (feedListener != null) {
                    Instrument instrument = instruments.get(instrumentKey);
                    double size = TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
                    double multiplier = priceResponse.getAmount() / size;
                    feedEvent(instrument, priceRecord, multiplier);
                }
            }
        }
    }

    @Override
    public void start(StrategyType strategyType, List<Instrument> instrumentsList) {
        List<Double> actualAmountMultipliers = CollectionUtils.isEmpty(AMOUNT_MULTIPLIERS) ?
                new ArrayList<>(List.of(1.0)) :
                AMOUNT_MULTIPLIERS.stream().map(Number::doubleValue).sorted(Comparator.reverseOrder()).collect(Collectors.toList());

        for (Instrument instr : instrumentsList) {
            instruments.put(instr.getKey(), instr);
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

        dexRTService.subscribe(, actualAmountMultipliers, TRADESIZE, this::onDexPriceUpdate);

        isRunning.set(true);
    }

    @Override
    public void stop() {
        isRunning.set(false);
        dexRTService.stop();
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
