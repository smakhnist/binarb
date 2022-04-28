package com.aa.binarb.exception;

public class BlockchainDataRetrievalException extends RuntimeException {
    public BlockchainDataRetrievalException(String message) {
        super(message);
    }

    public BlockchainDataRetrievalException(String message, Throwable cause) {
        super(message, cause);
    }
}
