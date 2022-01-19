package com.aa.binarb.service.pricerecord;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.DexName;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.DEXRTInstanceSelector;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import com.aa.binarb.util.ThreadUtil;
import com.aa.dexrt.api.DexOfferRT;
import com.aa.dexrt.api.RTErrorMessage;
import com.aa.dexrt.api.RTMessage;
import com.aa.dexrt.api.RTWelcomeMessage;
import com.aa.dexrt.api.request.DexrtRequest;
import com.aa.dexrt.api.request.InstrumentRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.Lists;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
@RequiredArgsConstructor
@Slf4j
@Conditional(StrategyType.SPREAD_HUNT_OR_BINANCE_EXIT_PRICE_RECORD_SUPPLIER.class)
public class DexVsBinancePriceRecordSupplier implements PriceRecordSupplier {

    @ReloadableValue("${binance.databank.delay.millis}")
    private Integer DATABANK_DELAY;

    @ReloadableValue("#{${binarb.price.amounts}}")
    private Map<String, Number> AMOUNTS;

    private final DatabankService databankService;
    private final DEXRTInstanceSelector dexrtInstanceSelector;
    private final HealthMonitor healthMonitor;

    private final WebSocketClient wsClient = new StandardWebSocketClient();
    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final Map<InstrumentKey, DexOfferRT> dexOfferRTMap = new HashMap<>();
    private final Map<String, DatabankQuote> databankQuoteMap = new HashMap<>();
    private WebSocketSession session;
    private Map<InstrumentKey, Instrument> instruments = new HashMap<>();
    private Map<String, List<Instrument>> pairToInstruments = new HashMap<>(); // pairName -> instruments from multiple DEXs

    private IFeedListener feedListener;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    public PriceRecord buildPriceRecord(Instrument instrument) {

        DexOfferRT dexOfferRT = dexOfferRTMap.get(instrument.getKey());
        DatabankQuote databankQuote = databankQuoteMap.get(instrument.getPair());

        return buildPriceRecord(dexOfferRT, databankQuote);
    }

    private PriceRecord buildPriceRecord(DexOfferRT dexOfferRT, DatabankQuote databankQuote) {
        if (databankQuote == null || dexOfferRT == null) {
            return null;
        }

        return PriceRecord.builder()
                .instrument(dexOfferRT.getPair())
                .dexName(DexName.valueOf(dexOfferRT.getDex()))
                .primaryDexTime(new Date(dexOfferRT.getTime()))
                .primaryDexBid(dexOfferRT.getBid())
                .primaryDexAsk(dexOfferRT.getAsk())
                .primaryDexBidSize(dexOfferRT.getAmount())
                .primaryDexAskSize(dexOfferRT.getAmount())

                .benchmarkBid(databankQuote.getBid())
                .benchmarkAsk(databankQuote.getAsk())
                .benchmarkBidSize(databankQuote.getBidSize())
                .benchmarkAskSize(databankQuote.getAskSize())
                .benchmarkTime(databankQuote.getTime())
                .createdDate(new Date())
                .build();
    }

    @Override
    public void start(List<Instrument> instrumentsList) {
        for (Instrument instr : instrumentsList) {
            instruments.put(instr.getKey(), instr);
            pairToInstruments.putIfAbsent(instr.getPair(), new ArrayList<>());
            pairToInstruments.get(instr.getPair()).add(instr);
        }

        try {
            session = wsClient.doHandshake(new TextWebSocketHandler() {
                @Override
                public void afterConnectionEstablished(WebSocketSession session) {
                    log.info("DexRT connection established. SessionId: {}.  ", session.getId());
                }

                @Override
                public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
                    log.error("dexrt session {} transport error: {}", session.getId(), exception.getMessage(), exception);
                }

                @Override
                public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
                    log.error("dexrt session {} connection has been closed with status: {}", session.getId(), status);
                }

                @Override
                public void handleTextMessage(WebSocketSession session, TextMessage message) {
                    String payload = message.getPayload();
                    try {
                        RTMessage rtMessage = OBJECT_MAPPER.readValue(payload, RTMessage.class);
                        if (rtMessage instanceof DexOfferRT) {
                            DexOfferRT dexOfferRT = (DexOfferRT) rtMessage;
                            String pair = dexOfferRT.getPair();
                            DexName dexName = DexName.valueOf(dexOfferRT.getDex());
                            InstrumentKey instrumentKey = new InstrumentKey(pair, dexName);
                            dexOfferRTMap.put(instrumentKey, dexOfferRT);
                            if (feedListener != null) {
                                PriceRecord priceRecord = buildPriceRecord(dexOfferRT, databankQuoteMap.get(pair));
                                if (priceRecord != null) {
                                    Instrument instrument = instruments.get(instrumentKey);
                                    synchronized (feedListener) {
                                        feedListener.onPriceRecord(instrument, priceRecord);
                                    }
                                }
                            }
                        } else if (rtMessage instanceof RTErrorMessage) {
                            RTErrorMessage rtErrorMessage = (RTErrorMessage) rtMessage;
                            log.error("Dexrt error: {}", rtErrorMessage.getErrorMessage());
                        } else if (rtMessage instanceof RTWelcomeMessage) {
                            RTWelcomeMessage rtWelcomeMessage = (RTWelcomeMessage) rtMessage;
                            log.info("Welcome response from dexrt server: {}", rtWelcomeMessage.getWelcomeInfo());
                        } else {
                            log.error("Unexpected dexrt message: {}", payload);
                        }
                    } catch (Exception e) {
                        log.error("handleTextMessage error. Payload: '{}':", payload, e);
                    }
                }
            }, dexrtInstanceSelector.getActiveWebsocketInstance()).get();

            List<InstrumentRequest> allRequests = new ArrayList<>();
            for (Instrument instrument : instrumentsList){
                String quoteCurrency = instrument.getQuoteCurrency();
                String quoteCurrencyTokenId = Objects.requireNonNull(ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(quoteCurrency));
                InstrumentRequest instrumentRequest = InstrumentRequest.builder()
                        .pair(instrument.getPair())
                        .tokenId(instrument.getPrimaryDexTokenId())
                        .quoteCurrencyTokenId(quoteCurrencyTokenId)
                        .amount(AMOUNTS.get(quoteCurrency).doubleValue())
                        .dex(instrument.getPrimaryDexName().name())
                        .dexTokenId(instrument.getExchangeTokenId())
                        .build();

                allRequests.add(instrumentRequest);
            }

            List<List<InstrumentRequest>> chunks = Lists.partition(allRequests, 20); // 20 is pretty good value (payload length of chunk is about 4500 bytes)
            for (List<InstrumentRequest> chunk : chunks) {
                DexrtRequest subscribeBidAsk = DexrtRequest.builder()
                        .operation("subscribe")
                        .instruments(chunk)
                        .clientTokenId("binarbTokenId")
                        .build();

                TextMessage requestMessage = new TextMessage(OBJECT_MAPPER.writeValueAsString(subscribeBidAsk));
                if (requestMessage.getPayloadLength() >= 8196) { // max websocket payload
                    log.error("!!! You're trying to send payload of length {} which isn't accepted", requestMessage.getPayloadLength());
                }
                session.sendMessage(requestMessage);
            }
        } catch (Exception e) {
            log.error("DexRT connection error:", e);
        }

        new Thread(() -> {
            isRunning.set(true);
            while (isRunning.get()) {
                StopWatch2 stopWatch = new StopWatch2();
                try {
                    Map<String, DatabankQuote> allQuotes = databankService.lastQuotes();
                    long callTime = stopWatch.time();
                    healthMonitor.getCurrentBinanceQuotesCallTime().set(callTime);
                    healthMonitor.getMaxBinanceQuotesCallTime().accumulateAndGet(callTime, Math::max);
                    healthMonitor.getAvgBinanceQuotesCallTime().addAngGet(callTime);

                    for (Map.Entry<String, DatabankQuote> entry : allQuotes.entrySet()) {
                        String pair = entry.getKey();
                        List<Instrument> instruments = pairToInstruments.get(pair);
                        if (!CollectionUtils.isEmpty(instruments)) { // yes all quotes from binance may have excessive pairs prices
                            DatabankQuote quote = entry.getValue();
                            DatabankQuote prevQuote = databankQuoteMap.put(pair, quote);
                            if (Objects.equals(quote, prevQuote)) {
                                for (Instrument instrument : instruments) {
                                    PriceRecord priceRecord = buildPriceRecord(dexOfferRTMap.get(instrument.getKey()), quote);
                                    if (priceRecord != null) {
                                        synchronized (feedListener) {
                                            feedListener.onPriceRecord(instrument, priceRecord);
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    log.error("Error in binance feed thread", e);
                } finally {
                    long iterationTime = stopWatch.stop();
                    healthMonitor.getCurrentBinanceProcessingTime().set(iterationTime);
                    healthMonitor.getMaxBinanceProcessingTime().accumulateAndGet(iterationTime, Math::max);
                    healthMonitor.getAvgBinanceProcessingTime().addAngGet(iterationTime);
                    ThreadUtil.safeSleep(DATABANK_DELAY);
                }
            }
        }).start();
    }

    @Override
    public void stop() {
        isRunning.set(false);
        try {
            session.close(CloseStatus.NORMAL);
        } catch (IOException e) {
            log.error("Error on closing session", e);
        }
        feedListener = null;
        dexOfferRTMap.clear();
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
