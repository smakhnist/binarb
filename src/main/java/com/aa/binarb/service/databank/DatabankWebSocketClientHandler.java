package com.aa.binarb.service.databank;

import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

public interface DatabankWebSocketClientHandler {
    void onMessage(TextMessage message);
    void onConnected(WebSocketSession session);
}