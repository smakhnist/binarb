package com.aa.ira.notifier.exception;

public class DeliveryException extends Exception {
    public DeliveryException(String message) {
        super(message);
    }

    public DeliveryException(Throwable cause) {
        super(cause);
    }
}
