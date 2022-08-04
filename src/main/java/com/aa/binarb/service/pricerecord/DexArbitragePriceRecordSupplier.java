package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.dexrt.api.entity.PriceResponse;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
@Conditional(StrategyType.DEX_ARBITRAGE_CONDITION.class)
public class DexArbitragePriceRecordSupplier implements PriceRecordSupplier {
    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;

    @ReloadableValue("#{${binarb.amount.multipliers}}")
    private List<Number> AMOUNT_MULTIPLIERS;

    private final DexRTService dexRTService;
    private final HealthMonitor healthMonitor;

    private final Map<InstrumentKey, Instrument> instruments = new HashMap<>();
    private final Map<String, List<Instrument>> pairToInstruments = new HashMap<>(); // pairName -> instruments from multiple DEXs

    private IFeedListener feedListener;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    public PriceRecord buildPriceRecord(Instrument instrument, double quoteCurrencySize) {
        PriceResponse priceResponse = dexRTService.getLastPrice(instrument.getKey(), quoteCurrencySize);
        return buildPriceRecord(priceResponse);
    }

    private PriceRecord buildPriceRecord(PriceResponse priceResponse) {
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
                .primaryDexLatestChangeBlockNumber(priceResponse.getLatestChangeBlockNumber())
                .benchmarkBid(0.0)
                .benchmarkAsk(0.0)
                .benchmarkBidSize(0.0)
                .benchmarkAskSize(0.0)
                .benchmarkTime(null)
                .benchmarkLocalTime(null)
                .benchmarkDepartureTime(null)
                .createdDate(NtpDateProvider.getAsDate())
                .isPrimaryUpdate(true)
                .build();
    }

    @Override
    public void start(List<Instrument> instrumentsList) {
        List<Double> actualAmountMultipliers = CollectionUtils.isEmpty(AMOUNT_MULTIPLIERS) ?
                new ArrayList<>(List.of(1.0)) :
                AMOUNT_MULTIPLIERS.stream().map(Number::doubleValue).sorted(Comparator.reverseOrder()).collect(Collectors.toList());

        for (Instrument instr : instrumentsList) {
            instruments.put(instr.getKey(), instr);
            pairToInstruments.putIfAbsent(instr.getPair(), new ArrayList<>());
            pairToInstruments.get(instr.getPair()).add(instr);
        }

        dexRTService.subscribe(actualAmountMultipliers, TRADESIZE, this::onDexPriceUpdate);

        isRunning.set(true);
    }

    private void onDexPriceUpdate(InstrumentKey instrumentKey, PriceResponse priceResponse) {
        if (priceResponse != null) {

            PriceRecord priceRecord = buildPriceRecord(priceResponse);

            if (feedListener != null) {
                Instrument instrument = instruments.get(instrumentKey);
                double size = TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
                double multiplier = priceResponse.getAmount() / size;
                feedEvent(instrument, priceRecord, multiplier);
            }
        }
    }

    private void feedEvent(Instrument instrument, PriceRecord priceRecord, double multiplier) {
        try {
            feedListener.onPriceRecord(instrument, priceRecord, multiplier);
        } catch (Exception e) {
            log.error("Failed process price", e);
        }
    }

    @Override
    public void stop() {
        isRunning.set(false);
        dexRTService.stop();
        feedListener = null;
        instruments.clear();
        healthMonitor.reset();
    }

    @Override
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
