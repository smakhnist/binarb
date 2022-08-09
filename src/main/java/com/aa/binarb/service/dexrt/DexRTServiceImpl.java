package com.aa.binarb.service.dexrt;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.dexrt.api.message.DexOfferRT;
import com.aa.binarb.service.dexrt.api.message.RTErrorMessage;
import com.aa.binarb.service.dexrt.api.message.RTMessage;
import com.aa.binarb.service.dexrt.api.message.RTWelcomeMessage;
import com.aa.binarb.service.dexrt.api.request.DexrtRequest;
import com.aa.binarb.service.dexrt.api.request.InstrumentRequest;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.websocket.BinarbWebSocketClient;
import com.aa.binarb.websocket.WebSocketClientHandler;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.Lists;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Service
@RequiredArgsConstructor
@Slf4j
public class DexRTServiceImpl implements DexRTService{
    @Value("${dexrt.websocket.endpoint}")
    private String DEXRT_WEBSOCKET_ENDPOINT;

    @Value("${dexrt.activateAllUpdates}")
    private String DEXRT_ACTIVATE_ALL_UPDATES_ENDPOINT;

    @Value("${dexrt.deactivateAllUpdates}")
    private String DEXRT_DEACTIVATE_ALL_UPDATES_ENDPOINT;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private final HealthMonitor healthMonitor;
    private final InstrumentService instrumentService;
    private final RestCaller restCaller;
    private BinarbWebSocketClient wsClient;
    private String clientId;

    private final Map<InstrumentKey, Map<Double, DexOfferRT>> lastPricesMap = new HashMap<>();

    @PostConstruct
    private void postConstruct() {
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    @Override
    public DexOfferRT getLastPrice(InstrumentKey instrumentKey, double amount) {
        Map<Double, DexOfferRT> offerToPriceResponse = getOfferToPriceResponse(instrumentKey);
        if (offerToPriceResponse != null) {
            return offerToPriceResponse.get(amount);
        }else {
            return null;
        }
    }

    @Override
    public Map<Double, DexOfferRT> getOfferToPriceResponse(InstrumentKey instrumentKey) {
        return lastPricesMap.get(instrumentKey);
    }

    @Override
    public void subscribe(List<Double> actualAmountMultipliers, Map<String, Number> tradesizes,
                          IDexRTPriceUpdateListener updateListener) {
        clientId = StrategyType.getStrategyType(ApplicationContextProvider.get().getEnvironment()) + "_" + UUID.randomUUID();

        WebSocketClientHandler dexrtWebSocketClientHandler = new WebSocketClientHandler() {
            @Override
            public void onMessage(TextMessage message) {
                String payload = message.getPayload();
                try {
                    RTMessage rtMessage = OBJECT_MAPPER.readValue(payload, RTMessage.class);
                    if (rtMessage instanceof RTWelcomeMessage) {
                        RTWelcomeMessage rtWelcomeMessage = (RTWelcomeMessage) rtMessage;
                        log.info("Welcome response from DexRT server: {}", rtWelcomeMessage.getWelcomeInfo());
                    } else if (rtMessage instanceof RTErrorMessage) {
                        RTErrorMessage rtErrorMessage = (RTErrorMessage) rtMessage;
                        log.error("Error response from DexRT server: {}", rtErrorMessage.getErrorMessage());
                    } else if (rtMessage instanceof DexOfferRT) {
                        healthMonitor.getLastDexRTUpdateTime().set(NtpDateProvider.getAsLong());

                        DexOfferRT dexOfferRT = (DexOfferRT) rtMessage;

                        InstrumentKey instrumentKey = new InstrumentKey(dexOfferRT.getPair(), DexInfo.valueOf(dexOfferRT.getDex()));
                        lastPricesMap.putIfAbsent(instrumentKey, new TreeMap<>(Comparator.reverseOrder()));
                        lastPricesMap.get(instrumentKey).put(dexOfferRT.getAmount(), dexOfferRT);

                        updateListener.onPriceUpdate(instrumentKey, dexOfferRT);
                    } else {
                        log.error("Unexpected message from DexRT {}", payload);
                    }

                }catch (Exception e) {
                    log.error("handleTextMessage error. Payload: '{}':", payload, e);
                }
            }

            @Override
            public void onConnected(WebSocketSession session) {
                List<InstrumentRequest> allRequests = new ArrayList<>();
                List<Instrument> instruments = instrumentService.getInstruments();

                for (Instrument instrument : instruments) {
                    Number tradeSize = tradesizes.get(instrument.getQuoteCurrency());
                    for (double multiplier : actualAmountMultipliers) {
                        double amount = tradeSize.doubleValue() * multiplier;
                        InstrumentRequest instrumentRequest = new InstrumentRequest(instrument.getPair(), instrument.getKey().getDex().name(), amount);
                        allRequests.add(instrumentRequest);
                    }
                }

                List<List<InstrumentRequest>> chunks = Lists.partition(allRequests, 20);

                for (List<InstrumentRequest> chunk : chunks) {
                    DexrtRequest subscribeRequest = DexrtRequest.builder()
                            .operation("subscribe")
                            .instruments(chunk)
                            .strategyType(StrategyType.getStrategyType(ApplicationContextProvider.get().getEnvironment()).name())
                            .clientId(clientId)
                            .build();

                    TextMessage requestMessage;

                    try {
                        requestMessage = new TextMessage(OBJECT_MAPPER.writeValueAsString(subscribeRequest));
                    } catch (JsonProcessingException e) {
                        throw new RuntimeException("Can't create request message", e);
                    }

                    if (requestMessage.getPayloadLength() >= 8196) { // max websocket payload
                        log.error("!!! You're trying to send payload of length {} which isn't accepted", requestMessage.getPayloadLength());
                    }


                    try {
                        session.sendMessage(requestMessage);
                    } catch (IOException e) {
                        log.error("Error during send message after connect", e);
                    }

                }
            }
        };

        wsClient = new BinarbWebSocketClient(DEXRT_WEBSOCKET_ENDPOINT, dexrtWebSocketClientHandler);

        try {
            wsClient.connect();
        }catch (Exception e) {
            throw new RuntimeException("DexRT connection error", e);
        }
    }

    @Override
    public void stop() {
        try {
            wsClient.close();
            clientId = null;
        } catch (IOException e) {
            log.error("Error on closing session", e);
        }
        lastPricesMap.clear();
    }

    @Override
    public void activateAllUpdatesMode(String pair) {
        try {
            restCaller.callForObject(DEXRT_ACTIVATE_ALL_UPDATES_ENDPOINT, HttpMethod.POST, Map.of("clientId", clientId, "pair", pair), Object.class);
        } catch (Exception e){
            log.error("Error on activateAllUpdatesMode for clientId '{}' and pair {}: ", clientId, pair, e);
        }
    }

    @Override
    public void deactivateAllUpdatesMode(String pair) {
        try {
            restCaller.callForObject(DEXRT_DEACTIVATE_ALL_UPDATES_ENDPOINT, HttpMethod.POST, Map.of("clientId", clientId, "pair", pair), Object.class);
        } catch (Exception e){
            log.error("Error on deactivateAllUpdatesMode for clientId '{}' and pair {}: ", clientId, pair, e);
        }
    }
}
