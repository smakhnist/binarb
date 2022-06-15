package com.aa.binarb.websocket;

import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

public interface WebSocketClientHandler {
    void onMessage(TextMessage message);
    void onConnected(WebSocketSession session);
}
