package com.aa.binarb.service.pricerecord;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.DexName;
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

    public PriceRecord buildPriceRecord(Instrument instrument) {
        String pairName = instrument.getPair();

        DexOfferRT dexOfferRT = dexOfferRTMap.get(pairName);
        if (dexOfferRT == null) {
            return null;
        }

        DatabankQuote databankQuote = databankService.lastQuote(pairName);

        return PriceRecord.builder()
                .instrument(pairName)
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
    public void start(List<Instrument> instruments) {
        try {
            session = wsClient.doHandshake(new TextWebSocketHandler() {
                @Override
                public void afterConnectionEstablished(WebSocketSession session) {
                    log.info("DexRT connection established. SessionId: {}.  ", session.getId());
                }

                @Override
                public void handleTextMessage(WebSocketSession session, TextMessage message) {
                    try {
                        String payload = message.getPayload();
                        Map<String, Object> rtMessage = OBJECT_MAPPER.readValue(payload, Map.class);
                        String messageType = (String)rtMessage.get("messageType");
                        if (DexOfferRT.QUOTE_MESSAGE_TYPE.equals(messageType)) {
                            DexOfferRT dexOffer = OBJECT_MAPPER.convertValue(rtMessage, DexOfferRT.class);
                            dexOfferRTMap.put(dexOffer.getPair(), dexOffer);
                        } else if (RTErrorMessage.ERROR_MESSAGE_TYPE.equals(messageType)) {
                            RTErrorMessage rtErrorMessage = OBJECT_MAPPER.convertValue(rtMessage, RTErrorMessage.class);
                            log.error("Dexrt error: {}", rtErrorMessage.getErrorMessage());
                        } else if (RTWelcomeMessage.WELCOME_MESSAGE_TYPE.equals(messageType)) {
                            RTWelcomeMessage rtWelcomeMessage = OBJECT_MAPPER.convertValue(rtMessage, RTWelcomeMessage.class);
                            log.info("Welcome response from dexrt server: {} ", rtWelcomeMessage.getWelcomeInfo());
                        } else {
                            log.error("Unexpected dexrt message: {}", payload);
                        }
                    } catch (Exception e) {
                        log.error("handleTextMessage error:", e);
                    }
                }
            }, dexrtEndpoint).get();

            List<InstrumentRequest> instrumentRequestList = new ArrayList<>();
            for (Instrument instrument : instruments){
                String quoteCurrency = instrument.getQuoteCurrency();
                String quoteCurrencyTokenId = Objects.requireNonNull(ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(quoteCurrency));
                InstrumentRequest instrumentRequest = InstrumentRequest.builder()
                        .pair(instrument.getPair())
                        .tokenId(instrument.getPrimaryDexTokenId())
                        .quoteCurrencyTokenId(quoteCurrencyTokenId)
                        .amount(AMOUNTS.get(quoteCurrency).doubleValue())
//                        .dexTokenId(ConfigurationConstants.DEX_NAME_TOKENS.get(instrument.getPrimaryDexName()))
                        .build();
                instrumentRequestList.add(instrumentRequest);
            }

            DexrtRequest subscribeBidAsk = DexrtRequest.builder()
                    .operation("subscribeBidAsk")
                    .instruments(instrumentRequestList)
                    .clientTokenId("binarbTokenId")
                    .build();
            session.sendMessage(new TextMessage(OBJECT_MAPPER.writeValueAsString(subscribeBidAsk)));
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
    public void onEntrySignal(PriceRecord priceRecord, Instrument instrument) {
    }

    public double getAmount(Instrument instrument) {
        String quoteCurrency = instrument.getQuoteCurrency();
        Number amount = AMOUNTS.get(quoteCurrency);
        if (amount == null) {
            throw new RuntimeException(String.format("Unable to get amount for %s", quoteCurrency));
        }
        return amount.doubleValue();
    }
}
