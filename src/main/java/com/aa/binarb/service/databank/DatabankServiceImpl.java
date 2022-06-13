package com.aa.binarb.service.databank;


import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.databank.dto.RTErrorMessage;
import com.aa.binarb.service.databank.dto.RTMessage;
import com.aa.binarb.service.databank.dto.RTQuotesMessage;
import com.aa.binarb.service.databank.dto.RTWelcomeMessage;
import com.aa.binarb.service.databank.model.ClientRequestVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.checkerframework.checker.units.qual.C;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

@Service
@RequiredArgsConstructor
@Slf4j
public class DatabankServiceImpl implements DatabankService {

    @Value("${databank.websocket.endpoint}")
    private String DATABANK_WEBSOCKET_ENDPOINT;

    @Value("${databank.apikey}")
    private String DATABANK_APIKEY;

    @Value("${databank.exchange.name}")
    private String DATABANK_EXCHANGE_NAME;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private DatabankWebSocketClient wsClient;
    private final Map<String, DatabankQuote> databankQuoteMap = new HashMap<>();

    @PostConstruct
    private void postConstruct() {
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    @Override
    public DatabankQuote lastQuote(String instrument) {
        return databankQuoteMap.get(instrument);
    }

    @Override
    public void subscribe(IDatabankPriceUpdateListener updateListener) {
        DatabankWebSocketClientHandler databankWebSocketClientHandler = new DatabankWebSocketClientHandler() {
            @Override
            public void onMessage(TextMessage message) {
                String payload = message.getPayload();
                try {
                    RTMessage rtMessage = OBJECT_MAPPER.readValue(payload, RTMessage.class);
                    if (rtMessage instanceof RTWelcomeMessage) {
                        RTWelcomeMessage rtWelcomeMessage = (RTWelcomeMessage) rtMessage;
                        log.info("Welcome response from databank rt server: {}", rtWelcomeMessage.getInfo());
                    } else if (rtMessage instanceof RTErrorMessage) {
                        RTErrorMessage rtErrorMessage = (RTErrorMessage) rtMessage;
                        log.error("Error response from databank rt server: {}", rtErrorMessage.getMessage());
                    } else if (rtMessage instanceof RTQuotesMessage) {
                        RTQuotesMessage rtQuotesMessage = (RTQuotesMessage) rtMessage;
                        String pair = databankSymbolToPair(rtQuotesMessage.getSymbol());
                        DatabankQuote databankQuote = rtQuotesMessage.getData();
                        databankQuoteMap.put(pair, databankQuote);

                        updateListener.onPriceUpdate(pair, databankQuote);
                    } else {
                        log.error("Unexcepted message from databank rt {}", payload);
                    }

                }catch (Exception e) {
                    log.error("handleTextMessage error. Payload: '{}':", payload, e);
                }
            }

            @Override
            public void onConnected(WebSocketSession session) {
                ClientRequestVO clientRequestVO = new ClientRequestVO();
                clientRequestVO.setOperation("subscribeQuotes");

                clientRequestVO.setExchanges(Collections.singletonList(DATABANK_EXCHANGE_NAME));
                clientRequestVO.setApikey(DATABANK_APIKEY);

                TextMessage requestMessage;
                try {
                    requestMessage = new TextMessage(OBJECT_MAPPER.writeValueAsString(clientRequestVO));
                } catch (JsonProcessingException e) {
                    throw new RuntimeException("Can't create request message", e);
                }


                try {
                    session.sendMessage(requestMessage);
                } catch (IOException e) {
                    log.error("Error during send message after connect", e);
                }
            }
        };
        wsClient = new DatabankWebSocketClient(DATABANK_WEBSOCKET_ENDPOINT, databankWebSocketClientHandler);

        try {
            wsClient.connect();
        }catch (Exception e) {
            throw new RuntimeException("Databank RT connection error", e);
        }

    }

    @Override
    public void stop() {
        try {
            wsClient.close();
        } catch (IOException e) {
            log.error("Error on closing session", e);
        }
        databankQuoteMap.clear();

    }

    private String pairToDatabankSymbol(String pair) {
        return String.format("%s:%s", DATABANK_EXCHANGE_NAME, pair);
    }

    private String databankSymbolToPair(String databankSymbol) {
        return databankSymbol.replaceAll(String.format("(?i)%s:",DATABANK_EXCHANGE_NAME), "");
    }
}
