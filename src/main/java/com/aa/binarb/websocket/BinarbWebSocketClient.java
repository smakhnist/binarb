package com.aa.binarb.websocket;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PongMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import javax.websocket.ContainerProvider;
import javax.websocket.WebSocketContainer;
import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
public class BinarbWebSocketClient implements Closeable {
    private static final long DEFAULT_CONNECTION_TIMEOUT = 30;

    private final AtomicReference<WebSocketSession> sessionRef = new AtomicReference<>();
    private final AtomicBoolean isClosed = new AtomicBoolean();

    private final String uri;
    private final WebSocketClient client;
    private final WebSocketClientHandlerWrapper clientWebSocketHandler;

    public BinarbWebSocketClient(String uri, WebSocketClientHandler clientHandler) {
        this.uri = uri;
        WebSocketContainer webSocketContainer = ContainerProvider.getWebSocketContainer();
        webSocketContainer.setDefaultMaxBinaryMessageBufferSize(512000);
        webSocketContainer.setDefaultMaxTextMessageBufferSize(512000);
        this.client = new StandardWebSocketClient(webSocketContainer);

        this.clientWebSocketHandler = new WebSocketClientHandlerWrapper(clientHandler) {
            private final AtomicInteger attempts = new AtomicInteger();
            private final ScheduledExecutorService resubscribeExecutor = Executors.newSingleThreadScheduledExecutor();
            private final AtomicReference<ScheduledFuture<?>> reconnectFutureRef = new AtomicReference<>();

            @Override
            public void onReconnect() {
                stop(false);

                sessionRef.set(null);

                Runnable reconnectTask = new Runnable() {
                    @Override
                    public void run() {
                        if (isClosed.get()) {
                            stop(true);
                            return;
                        }
                        log.info("Reconnect, amount of attempts={}", attempts.get());
                        try {
                            connect();
                            reconnectFutureRef.set(null);
                            attempts.set(0);
                        } catch (Exception e) {
                            attempts.incrementAndGet();
                            long delay = attempts.get() > 5 ? 5 * 60 : 5;
                            reconnectFutureRef.set(resubscribeExecutor.schedule(this, delay, TimeUnit.SECONDS));
                        }
                    }
                };
                reconnectFutureRef.set(resubscribeExecutor.schedule(reconnectTask, 0, TimeUnit.MILLISECONDS));
            }

            @Override
            public void onStop() {
                stop(true);
            }

            private void stop(boolean shutdown) {
                ScheduledFuture<?> reconnectFuture = reconnectFutureRef.getAndSet(null);
                if (reconnectFuture != null) reconnectFuture.cancel(true);
                if (shutdown) {
                    log.info("Shutdown resubscribe executor");
                    resubscribeExecutor.shutdownNow();
                    try {
                        resubscribeExecutor.awaitTermination(10, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {
                    }
                }
            }
        };
    }


    @Override
    public void close() throws IOException {
        if (isClosed.compareAndSet(false, true)) {
            WebSocketSession session = sessionRef.getAndSet(null);
            if (session != null && session.isOpen()) {
                session.close();
            }
        }
    }

    public void connect() throws Exception {
        sessionRef.compareAndSet(null, client.doHandshake(new DefaultWebSocketHandler(clientWebSocketHandler), uri).get(DEFAULT_CONNECTION_TIMEOUT, TimeUnit.SECONDS));
    }

    @AllArgsConstructor
    private static abstract class WebSocketClientHandlerWrapper implements WebSocketClientHandler {
        private final WebSocketClientHandler messageHandler;

        abstract void onReconnect();

        abstract void onStop();

        @Override
        public void onMessage(TextMessage message) {messageHandler.onMessage(message);}

        @Override
        public void onConnected(WebSocketSession session) {messageHandler.onConnected(session);}
    }

    @AllArgsConstructor
    private static class DefaultWebSocketHandler extends TextWebSocketHandler {
        private final WebSocketClientHandlerWrapper handler;

        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws Exception {
            log.info("Connection established. Session id={}", session.getId());
            super.afterConnectionEstablished(session);
            handler.onConnected(session);
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
            super.handleTextMessage(session, message);
            handler.onMessage(message);
        }

        @Override
        protected void handlePongMessage(WebSocketSession session, PongMessage message) throws Exception {
            super.handlePongMessage(session, message);
        }

        @Override
        public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
            log.warn("Transport error={}. Session id={}", exception.getMessage(), session.getId());
            super.handleTransportError(session, exception);
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
            super.afterConnectionClosed(session, status);
            if (status.equalsCode(CloseStatus.NORMAL)) {
                log.info("Connection closed. Session id={}", session.getId());
                handler.onStop();
            } else {
                log.info("Connection closed. Session id={}, status={}", session.getId(), status);
                if (status.equalsCode(CloseStatus.GOING_AWAY)
                        || status.equalsCode(CloseStatus.SERVER_ERROR)
                        || status.equalsCode(CloseStatus.NO_CLOSE_FRAME)
                        || status.equalsCode(CloseStatus.SERVICE_RESTARTED)) {
                    handler.onReconnect();
                }
            }
        }
    }
}