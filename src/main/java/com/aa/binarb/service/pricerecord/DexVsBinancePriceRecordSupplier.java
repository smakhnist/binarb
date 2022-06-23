package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.dexrt.api.entity.PriceResponse;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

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

    private final DatabankService databankService;
    private final DexRTService dexRTService;
    private final HealthMonitor healthMonitor;
    private final AuditService auditService;

    private final Map<InstrumentKey, Instrument> instruments = new HashMap<>();
    private final Map<String, List<Instrument>> pairToInstruments = new HashMap<>(); // pairName -> instruments from multiple DEXs
    private List<Number> actualAmountMultipliers;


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
                .benchmarkTime(databankQuote.getTime())
                .createdDate(NtpDateProvider.getAsDate())
                .build();
    }

    private void onDatabankPriceUpdate(String pair, DatabankQuote databankQuote) {
        List<Instrument> instruments = pairToInstruments.get(pair);
        if (!CollectionUtils.isEmpty(instruments)) { // yes all quotes from binance may have excessive pairs prices
            for (Instrument instrument : instruments) {
                for (int multIndex = 0; multIndex< actualAmountMultipliers.size(); ++multIndex) {
                    double multiplier = actualAmountMultipliers.get(multIndex).doubleValue();
                    PriceRecord priceRecord = buildPriceRecord(dexRTService.getLastPrice(instrument.getKey(), multiplier), databankQuote);
                    if (priceRecord != null) {
                        if (feedListener != null) {
                            synchronized (feedListener) {
                                feedListener.onPriceRecord(instrument, priceRecord, multiplier);
                            }
                        }
                    }
                }
            }
        }
    }

    private void onDexPriceUpdate(InstrumentKey instrumentKey, PriceResponse priceResponse) {
        if (priceResponse != null) {
            PriceRecord priceRecord = buildPriceRecord(priceResponse, databankService.lastQuote(priceResponse.getPair()));
                if (priceRecord != null) {
                    if (feedListener != null) {
                        try {
                            Instrument instrument = instruments.get(instrumentKey);
                            double size = TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
                            double multiplier = priceResponse.getAmount() / size;
                            synchronized (feedListener) {
                                feedListener.onPriceRecord(instrument, priceRecord, multiplier);
                            }
                        } catch (Exception e) {
                            log.error("Failed process price", e);
                    }
                    }
                }
        }
    }

    @Override
    public void start(List<Instrument> instrumentsList) {
        actualAmountMultipliers = CollectionUtils.isEmpty(AMOUNT_MULTIPLIERS) ? new ArrayList<>(List.of(1.0)) : AMOUNT_MULTIPLIERS;
        actualAmountMultipliers.sort((o1, o2) -> (int)(o2.doubleValue() - o1.doubleValue())); // sort descending

        for (Instrument instr : instrumentsList) {
            instruments.put(instr.getKey(), instr);
            pairToInstruments.putIfAbsent(instr.getPair(), new ArrayList<>());
            pairToInstruments.get(instr.getPair()).add(instr);
        }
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
