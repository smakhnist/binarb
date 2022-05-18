package com.aa.binarb.service.blockchain.price.service;

import lombok.extern.slf4j.Slf4j;
import org.java_websocket.framing.CloseFrame;
import org.web3j.protocol.websocket.WebSocketClient;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Created by katerina on 14-Jan-2022.
 */
@Slf4j
public class BlockchainWebSocketClient extends WebSocketClient {
    private final long reconnectTimeoutSeconds;
    private final ScheduledExecutorService reconnectExecutor;
    private final AtomicReference<ScheduledFuture<?>> reconnectFutureRef = new AtomicReference<>();
    private final AtomicBoolean isClosed = new AtomicBoolean();
    private final AtomicBoolean isReconnectingClose = new AtomicBoolean();

    public BlockchainWebSocketClient(URI serverUri, Map<String, String> httpHeaders, long reconnectTimeoutSeconds) {
        super(serverUri, httpHeaders);
        this.reconnectTimeoutSeconds = reconnectTimeoutSeconds;
        this.reconnectExecutor = Executors.newSingleThreadScheduledExecutor();
    }

    private void doReconnect() {
        if (isClosed.get()) return;

        log.warn("Websocket connection closed. Attempt to reconnect");
        ScheduledFuture<?> reconnectFuture = reconnectFutureRef.getAndSet(null);
        if (reconnectFuture != null) {
            reconnectFuture.cancel(true);
        }
        reconnectFutureRef.set(reconnectExecutor.schedule(new Runnable() {
            @Override
            public void run() {
                if (isClosed.get() || Thread.interrupted()) return;

                try {
                    log.info("Try to reconnect");
                    while (!reconnectBlocking()) {
                        if (isClosed.get() || Thread.interrupted()) break;

                        reconnectFutureRef.set(reconnectExecutor.schedule(this, reconnectTimeoutSeconds, TimeUnit.SECONDS));
                    }
                    reconnectFutureRef.set(null);
                } catch (InterruptedException ignored) {
                }
            }
        }, reconnectTimeoutSeconds, TimeUnit.SECONDS));
    }

    @Override
    public void close() {
        if (!isReconnectingClose.get()) {
            isClosed.set(true);
        }
        super.close();
        if (!isReconnectingClose.compareAndSet(true, false)) {
            isClosed.set(true);
        }

        if (isClosed.get()) {
            ScheduledFuture<?> reconnectFuture = reconnectFutureRef.getAndSet(null);
            if (reconnectFuture != null) reconnectFuture.cancel(true);
            reconnectExecutor.shutdown();
        }
    }

    @Override
    public boolean reconnectBlocking() throws InterruptedException {
        if (isClosed.get()) throw new InterruptedException("Closed by user");

        isReconnectingClose.set(true);
        return super.reconnectBlocking();
    }

    @Override
    public void closeBlocking() throws InterruptedException {
        if (isClosed.get()) throw new InterruptedException("Closed by user");

        super.closeBlocking();
    }

    @Override
    public boolean connectBlocking() throws InterruptedException {
        if (isClosed.get()) throw new InterruptedException("Closed by user");

        return super.connectBlocking();
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        if (remote || code != CloseFrame.NORMAL) {
            doReconnect();
        }
        super.onClose(code, reason, remote);
    }
}
