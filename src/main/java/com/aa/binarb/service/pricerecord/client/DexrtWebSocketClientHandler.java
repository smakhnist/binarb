package com.aa.binarb.service.pricerecord.client;

import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

public interface DexrtWebSocketClientHandler {
    void onMessage(TextMessage message);
    void onConnected(WebSocketSession session);
}
