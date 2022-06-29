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
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.dexrt.api.entity.PriceResponse;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import com.aa.binarb.util.ThreadUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

@Component
@RequiredArgsConstructor
@Slf4j
@Conditional(StrategyType.SPREAD_HUNT_OR_BINANCE_EXIT_PRICE_RECORD_SUPPLIER.class)
public class DexVsBinancePriceRecordSupplier implements PriceRecordSupplier {

    @ReloadableValue("${binance.databank.delay.millis}")
    private Integer DATABANK_DELAY;

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;

    @ReloadableValue("#{${binarb.amount.multipliers}}")
    private List<Number> AMOUNT_MULTIPLIERS;

    @ReloadableValue("${binarb.price.record.pool.size}")
    private int PRICE_RECORD_POOL_SIZE;

    private final DatabankService databankService;
    private final DexRTService dexRTService;
    private final HealthMonitor healthMonitor;

    private final Map<InstrumentKey, Instrument> instruments = new HashMap<>();
    private final Map<String, List<Instrument>> pairToInstruments = new HashMap<>(); // pairName -> instruments from multiple DEXs
    private List<Double> actualAmountMultipliers;

    private Map<String, ThreadPoolExecutor> instrumentToExecutor;
    private ThreadPoolExecutor lastExecutorInMap;


    private IFeedListener feedListener;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    public PriceRecord buildPriceRecord(Instrument instrument, double quoteCurrencySize) {
        PriceResponse priceResponse = dexRTService.getLastPrice(instrument.getKey(), quoteCurrencySize);
        DatabankQuote databankQuote = databankService.lastQuote(instrument.getPair());

        return buildPriceRecord(priceResponse, databankQuote);
    }

    private PriceRecord buildPriceRecord(PriceResponse priceResponse, DatabankQuote databankQuote) {
        if (databankQuote == null || priceResponse == null) {
            return null;
        }

        return PriceRecord.builder()
                .instrument(priceResponse.getPair())
                .dexInfo(DexInfo.valueOf(priceResponse.getDex()))
                .primaryDexRTDepartureTime(priceResponse.getDexRTDepartureTime() != null ? new Date(priceResponse.getDexRTDepartureTime()) : null)
                .primaryDexBid(priceResponse.getBidPrice())
                .primaryDexAsk(priceResponse.getAskPrice())
                .primaryDexBidSize(priceResponse.getAmount())
                .primaryDexAskSize(priceResponse.getAmount())
                .primaryDexBidPath(priceResponse.getBidPath())
                .primaryDexAskPath(priceResponse.getAskPath())
                .primaryDexBidPairs(priceResponse.getBidPairs())
                .primaryDexAskPairs(priceResponse.getAskPairs())
                .primaryDexTime(new Date(priceResponse.getTime()))
                .benchmarkBid(databankQuote.getBid())
                .benchmarkAsk(databankQuote.getAsk())
                .benchmarkBidSize(databankQuote.getBidSize())
                .benchmarkAskSize(databankQuote.getAskSize())
                .benchmarkTime(new Date(databankQuote.getTime()))
                .createdDate(NtpDateProvider.getAsDate())
                .build();
    }

    private void onDatabankPriceUpdate(String pair, DatabankQuote databankQuote) {
        List<Instrument> instruments = pairToInstruments.get(pair);
        if (!CollectionUtils.isEmpty(instruments)) { // yes all quotes from binance may have excessive pairs prices
            for (Instrument instrument : instruments) {
                Map<Double, PriceResponse> offerToPriceResponse = dexRTService.getOfferToPriceResponse(instrument.getKey());
                if (offerToPriceResponse != null) {
                    int i = 0;
                    for (Map.Entry<Double, PriceResponse> entry : offerToPriceResponse.entrySet()){
                        PriceRecord priceRecord = buildPriceRecord(entry.getValue(), databankQuote);
                        if (priceRecord != null) {
                            priceRecord.setIsPrimaryUpdate(false);
                            if (feedListener != null) {
                                feedEvent(instrument, priceRecord, actualAmountMultipliers.get(i));
                            }
                        }
                        ++i;
                    }
                }

            }
        }
    }

    private void feedEvent(Instrument instrument, PriceRecord priceRecord, double multiplier) {
        ThreadPoolExecutor executor = instrumentToExecutor.get(instrument.getPair());
        executor.execute(() -> {
            StopWatch2 stopWatch = new StopWatch2();
            try {
                feedListener.onPriceRecord(instrument, priceRecord, multiplier);
            } catch (Exception e) {
                log.error("Failed process price", e);
            } finally {
                healthMonitor.getQuoteProcessingTime().add(stopWatch.stop());
            }
        });
        if (PRICE_RECORD_POOL_SIZE == 1 || executor != lastExecutorInMap) { // last executor may have a smaller set of instruments to serve
            healthMonitor.getBinarbProcessorPoolQueueSize().add(executor.getQueue().size());
        }
    }

    private void onDexPriceUpdate(InstrumentKey instrumentKey, PriceResponse priceResponse) {
        if (priceResponse != null) {
            PriceRecord priceRecord = buildPriceRecord(priceResponse, databankService.lastQuote(priceResponse.getPair()));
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
    public void start(List<Instrument> instrumentsList) {
        actualAmountMultipliers = CollectionUtils.isEmpty(AMOUNT_MULTIPLIERS) ?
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
        lastExecutorInMap = executors.get(executors.size() - 1);

        databankService.subscribe(this::onDatabankPriceUpdate);
        dexRTService.subscribe(actualAmountMultipliers, TRADESIZE, this::onDexPriceUpdate);

        isRunning.set(true);
    }

    @Override
    public void stop() {
        isRunning.set(false);
        dexRTService.stop();
        databankService.stop();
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

    @Override
    public void onEntrySignal(PriceRecord priceRecord, Instrument instrument) {
    }
}
