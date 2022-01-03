package com.aa.binarb.service.pricerecord;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;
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

    @Value("${dexrt.endpoint}")
    private String dexrtEndpoint;

    @Value("${dexrt.exchange}")
    private String dexrtExchange;

    @Value("#{${binarb.price.amounts}}") // not @ReloadableValue. Restart of engine is mandatory!
    private Map<String, Number> AMOUNTS;

    private final DatabankService databankService;

    private final WebSocketClient wsClient = new StandardWebSocketClient();
    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final Map<String, DexOfferRT> dexOfferRTMap = new HashMap<>();
    private WebSocketSession session;
    private Map<String, Instrument> instruments;
    private IFeedListener feedListener;

    public PriceRecord buildPriceRecord(Instrument instrument) {
        String pairName = instrument.getPair();

        DexOfferRT dexOfferRT = dexOfferRTMap.get(pairName);
        if (dexOfferRT == null) {
            return null;
        }
        return buildPriceRecord(dexOfferRT);
    }

    private PriceRecord buildPriceRecord(DexOfferRT dexOfferRT) {

        DatabankQuote databankQuote = databankService.lastQuote(dexOfferRT.getPair());

        return PriceRecord.builder()
                .instrument(dexOfferRT.getPair())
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
        instruments = instrumentsList.stream().collect(Collectors.toMap(Instrument::getPair, Function.identity()));
        try {
            session = wsClient.doHandshake(new TextWebSocketHandler() {
                @Override
                public void afterConnectionEstablished(WebSocketSession session) {
                    log.info("DexRT connection established. SessionId: {}.  ", session.getId());
                }

                @Override
                public void handleTextMessage(WebSocketSession session, TextMessage message) {
                    String payload = message.getPayload();
                    try {
                        RTMessage rtMessage = OBJECT_MAPPER.readValue(payload, RTMessage.class);
                        if (rtMessage instanceof DexOfferRT) {
                            DexOfferRT dexOfferRT = (DexOfferRT) rtMessage;
                            dexOfferRTMap.put(dexOfferRT.getPair(), dexOfferRT);
                            if (feedListener != null) {
                                PriceRecord priceRecord = buildPriceRecord(dexOfferRT);
                                Instrument instrument = instruments.get(dexOfferRT.getPair());
                                feedListener.onPriceRecord(instrument, priceRecord);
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
            }, dexrtEndpoint).get();

            List<InstrumentRequest> allRequests = new ArrayList<>();
            for (Instrument instrument : instrumentsList){
                String quoteCurrency = instrument.getQuoteCurrency();
                String quoteCurrencyTokenId = Objects.requireNonNull(ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(quoteCurrency));
                InstrumentRequest instrumentRequest = InstrumentRequest.builder()
                        .pair(instrument.getPair())
                        .tokenId(instrument.getPrimaryDexTokenId())
                        .quoteCurrencyTokenId(quoteCurrencyTokenId)
                        .amount(AMOUNTS.get(quoteCurrency).doubleValue())
//                        .dexTokenId(ConfigurationConstants.DEX_NAME_TOKENS.get(instrument.getPrimaryDexName()))
                        .build();

                allRequests.add(instrumentRequest);
            }

            List<List<InstrumentRequest>> chunks = Lists.partition(allRequests, 20); // 20 is pretty good value (payload length of chunk is about 4500 bytes)
            for (List<InstrumentRequest> chunk : chunks) {
                DexrtRequest subscribeBidAsk = DexrtRequest.builder()
                        .operation("subscribeBidAsk")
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
    }

    @Override
    public void stop() {
        try {
            session.close(CloseStatus.NORMAL);
        } catch (IOException e) {
            log.error("Error on closing session", e);
        }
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
