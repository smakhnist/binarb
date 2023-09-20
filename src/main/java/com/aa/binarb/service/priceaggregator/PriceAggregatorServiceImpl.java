package com.aa.binarb.service.priceaggregator;



import com.aa.binarb.domain.Exchange;
import com.aa.binarb.service.priceaggregator.dto.PriceQuote;

import com.aa.binarb.service.priceaggregator.dto.PriceAggregatorErrorMessage;
import com.aa.binarb.service.priceaggregator.dto.PriceAggregatorMessage;
import com.aa.binarb.service.priceaggregator.dto.PriceAggregatorQuotesMessage;
import com.aa.binarb.service.priceaggregator.dto.PriceAggregatorWelcomeMessage;
import com.aa.binarb.service.priceaggregator.model.ClientRequestVO;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.websocket.BinarbWebSocketClient;
import com.aa.binarb.websocket.WebSocketClientHandler;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
@Slf4j
public class PriceAggregatorServiceImpl implements PriceAggregatorService {

    @Value("${price.aggregator.websocket.endpoint}")
    private String PRICE_AGGREGATOR_WEBSOCKET_ENDPOINT;
    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final HealthMonitor healthMonitor;
    private BinarbWebSocketClient wsClient;
    private final Map<String, Map<Exchange, PriceQuote>> lastQuotes = new HashMap<>();

    @PostConstruct
    private void postConstruct()
    {
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    @Override
    public Map<Exchange, PriceQuote> lastQuotes(String instrument) {
        return lastQuotes.get(instrument);
    }

    @Override
    public void subscribe(IPriceAggregatorUpdateListener updateListener) {
        WebSocketClientHandler databankWebSocketClientHandler = new WebSocketClientHandler() {
            @Override
            public void onMessage(TextMessage message) {
                String payload = message.getPayload();
                try {
                    PriceAggregatorMessage PriceAggregatorMessage = OBJECT_MAPPER.readValue(payload, PriceAggregatorMessage.class);
                    if (PriceAggregatorMessage instanceof PriceAggregatorWelcomeMessage) {
                        PriceAggregatorWelcomeMessage rtWelcomeMessage = (PriceAggregatorWelcomeMessage) PriceAggregatorMessage;
                        log.info("Welcome response from priceAggregator server: {}", rtWelcomeMessage.getInfo());
                    } else if (PriceAggregatorMessage instanceof PriceAggregatorErrorMessage) {
                        PriceAggregatorErrorMessage rtErrorMessage = (PriceAggregatorErrorMessage) PriceAggregatorMessage;
                        log.error("Error response from priceAggregator server: {}", rtErrorMessage.getMessage());
                    } else if (PriceAggregatorMessage instanceof PriceAggregatorQuotesMessage) {
                        PriceAggregatorQuotesMessage rtQuotesMessage = (PriceAggregatorQuotesMessage) PriceAggregatorMessage;
                        String pair = rtQuotesMessage.getSymbol().replace("/", "").toUpperCase();
                        PriceQuote priceQuote = rtQuotesMessage.getData();
                        Exchange exchange = Exchange.fromString(rtQuotesMessage.getExchange());
                        lastQuotes.putIfAbsent(pair, new HashMap<>());
                        lastQuotes.get(pair).put(exchange, priceQuote);

                        healthMonitor.getLastPriceAggregatorUpdateTimes().putIfAbsent(exchange, new AtomicLong());
                        healthMonitor.getLastPriceAggregatorUpdateTimes().get(exchange).set(priceQuote.getLocalTime());

                        updateListener.onPriceUpdate(pair, exchange, priceQuote);
                    } else {
                        log.error("Unexpected message from databank rt {}", payload);
                    }

                }catch (Exception e) {
                    log.error("handleTextMessage error. Payload: '{}':", payload, e);
                }
            }

            @Override
            public void onConnected(WebSocketSession session) {
                ClientRequestVO clientRequestVO = new ClientRequestVO();
                clientRequestVO.setOperation("subscribe");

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
        wsClient = new BinarbWebSocketClient(PRICE_AGGREGATOR_WEBSOCKET_ENDPOINT, databankWebSocketClientHandler);

        try {
            wsClient.connect();
        }catch (Exception e) {
            throw new RuntimeException("PriceAggregator connection error", e);
        }

    }

    @Override
    public void stop() {
        try {
            wsClient.close();
        } catch (IOException e) {
            log.error("Error on closing session", e);
        }
        lastQuotes.clear();
    }
}
