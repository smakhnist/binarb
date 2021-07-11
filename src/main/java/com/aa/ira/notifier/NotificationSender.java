package com.aa.ira.notifier;

import java.util.concurrent.Executors;

import com.aa.ira.notifier.exception.DeliveryException;

public interface NotificationSender {
    default void sendMessageAsync(String receiver, String message) {
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            @Override
            public void run() {
                sendMessageQuietly(receiver, message);
            }
        });
    }

    void sendMessageQuietly(String receiver, String message);

    void sendMessage(String receiver, String message) throws DeliveryException;
}
