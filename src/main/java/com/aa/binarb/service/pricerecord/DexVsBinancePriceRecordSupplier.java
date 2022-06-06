package com.aa.binarb.service.pricerecord;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.blockchain.price.service.BlockChainPriceService;
import com.aa.binarb.service.blockchain.price.service.entities.PriceResponse;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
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

    private final DatabankService databankService;
    private final HealthMonitor healthMonitor;
    private final AuditService auditService;

    private final BlockChainPriceService blockChainPriceService;
    private List<Map<InstrumentKey, PriceResponse>> priceResponseMap;
    private final Map<String, DatabankQuote> databankQuoteMap = new HashMap<>();
    private final Map<InstrumentKey, Instrument> instruments = new HashMap<>();
    private final Map<String, List<Instrument>> pairToInstruments = new HashMap<>(); // pairName -> instruments from multiple DEXs
    private List<Number> actualAmountMultipliers;


    private IFeedListener feedListener;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    public PriceRecord buildPriceRecord(Instrument instrument, double quoteCurrencySize) {
        PriceResponse priceResponse = blockChainPriceService.getPrice(instrument, quoteCurrencySize);
        DatabankQuote databankQuote = databankQuoteMap.get(instrument.getPair());

        return buildPriceRecord(priceResponse, databankQuote);
    }

    public PriceRecord buildPriceRecordWithMultIndex(Instrument instrument, int multiplierIndex) {
        PriceResponse priceResponse = priceResponseMap.get(multiplierIndex).get(instrument.getKey());
        DatabankQuote databankQuote = databankQuoteMap.get(instrument.getPair());

        return buildPriceRecord(priceResponse, databankQuote);
    }

    private PriceRecord buildPriceRecord(PriceResponse priceResponse, DatabankQuote databankQuote) {
        if (databankQuote == null || priceResponse == null) {
            return null;
        }

        return PriceRecord.builder()
                .instrument(priceResponse.getPair())
                .dexInfo(DexInfo.valueOf(priceResponse.getDex()))
                .primaryDexTime(new Date(priceResponse.getTime()))
                .primaryDexBid(priceResponse.getBidPrice())
                .primaryDexAsk(priceResponse.getAskPrice())
                .primaryDexBidSize(priceResponse.getAmount())
                .primaryDexAskSize(priceResponse.getAmount())
                .primaryDexBidPath(priceResponse.getBidPath())
                .primaryDexAskPath(priceResponse.getAskPath())
                .primaryDexBidPairs(priceResponse.getBidPairs())
                .primaryDexAskPairs(priceResponse.getAskPairs())

                .benchmarkBid(databankQuote.getBid())
                .benchmarkAsk(databankQuote.getAsk())
                .benchmarkBidSize(databankQuote.getBidSize())
                .benchmarkAskSize(databankQuote.getAskSize())
                .benchmarkTime(databankQuote.getTime())
                .createdDate(NtpDateProvider.getAsDate())
                .build();
    }

    private void onPriceUpdate(InstrumentKey instrumentKey) {
        Instrument instrument = instruments.get(instrumentKey);
        String pair = instrument.getPair();
        for (int multIndex = 0; multIndex< actualAmountMultipliers.size(); ++multIndex){
            try {
                double size = actualAmountMultipliers.get(multIndex).doubleValue() * TRADESIZE.get(instrument.getQuoteCurrency()).doubleValue();
                PriceResponse priceResponse = blockChainPriceService.getPrice(instrument, size);
                if (priceResponse != null) {
                    if (feedListener != null) {
                        PriceResponse prevResponse = priceResponseMap.get(multIndex).get(instrumentKey);
                        if (priceResponse.hasPriceChanged(prevResponse)) {
                            PriceRecord priceRecord = buildPriceRecord(priceResponse, databankQuoteMap.get(pair));
                            if (priceRecord != null) {
                                synchronized (feedListener) {
                                    feedListener.onPriceRecord(instrument, priceRecord, actualAmountMultipliers.get(multIndex).doubleValue());
                                }
                            }
                        }
                    }
                    priceResponseMap.get(multIndex).put(instrumentKey, priceResponse);
                }
            } catch (Exception e) {
                log.error("Can not get price", e);
            }
        }
    }

    @Override
    public void start(List<Instrument> instrumentsList) {
        actualAmountMultipliers = CollectionUtils.isEmpty(AMOUNT_MULTIPLIERS) ? new ArrayList<>(List.of(1.0)) : AMOUNT_MULTIPLIERS;
        actualAmountMultipliers.sort((o1, o2) -> (int)(o2.doubleValue() - o1.doubleValue())); // sort descending
        priceResponseMap = new ArrayList<>(actualAmountMultipliers.size());
        actualAmountMultipliers.forEach(multiplier -> priceResponseMap.add(new HashMap<>()));

        for (Instrument instr : instrumentsList) {
            instruments.put(instr.getKey(), instr);
            pairToInstruments.putIfAbsent(instr.getPair(), new ArrayList<>());
            pairToInstruments.get(instr.getPair()).add(instr);
        }

        new Thread(() -> {
            isRunning.set(true);
            while (isRunning.get()) {
                StopWatch2 stopWatch = new StopWatch2();
                try {
                    Map<String, DatabankQuote> allQuotes;
                    try {
                        allQuotes = databankService.lastQuotes();
                    } catch (Throwable e) {
                        allQuotes = Collections.emptyMap();
                        log.error("error getting binance quotes", e);
                        auditService.audit(AuditType.BINANCE_QUOTES_REST_ERROR, "error getting binance quotes", e);
                    } finally {
                        long callTime = stopWatch.time();
                        healthMonitor.getBinanceQuotesCallTime().add(callTime);
                    }

                    for (Map.Entry<String, DatabankQuote> entry : allQuotes.entrySet()) {
                        String pair = entry.getKey();
                        List<Instrument> instruments = pairToInstruments.get(pair);
                        if (!CollectionUtils.isEmpty(instruments)) { // yes all quotes from binance may have excessive pairs prices
                            DatabankQuote quote = entry.getValue();
                            DatabankQuote prevQuote = databankQuoteMap.put(pair, quote);
                            if (!Objects.equals(quote, prevQuote)) {
                                for (Instrument instrument : instruments) {
                                    for (int multIndex = 0; multIndex< actualAmountMultipliers.size(); ++multIndex) {
                                        PriceRecord priceRecord = buildPriceRecord(priceResponseMap.get(multIndex).get(instrument.getKey()), quote);
                                        if (priceRecord != null) {
                                            synchronized (feedListener) {
                                                feedListener.onPriceRecord(instrument, priceRecord, actualAmountMultipliers.get(multIndex).doubleValue());
                                            }
                                        }
                                    }
                                }
                            }
                            databankQuoteMap.put(pair, quote);
                        }
                    }
                } catch (Exception e) {
                    log.error("error processing binance quotes", e);
                    auditService.audit(AuditType.BINANCE_QUOTES_PROCESSING_ERROR, "error processing binance quotes", e);
                } finally {
                    long iterationTime = stopWatch.stop();
                    healthMonitor.getBinanceProcessingTime().add(iterationTime);
                    ThreadUtil.safeSleep(DATABANK_DELAY);
                }
            }
        }).start();


        blockChainPriceService.addPriceUpdateListener(this::onPriceUpdate);
        blockChainPriceService.start(instrumentsList);
    }

    @Override
    public void stop() {
        isRunning.set(false);
        try {
            blockChainPriceService.stop();
        } catch (IOException e) {
            log.error("Error on closing session", e);
        }
        feedListener = null;
        priceResponseMap.clear();
        databankQuoteMap.clear();
        instruments.clear();
        healthMonitor.resetTimingStatistics();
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
