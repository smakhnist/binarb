package com.aa.binarb.exception;

public class BlockChainPriceServiceException extends RuntimeException {
    public BlockChainPriceServiceException(String message) {
        super(message);
    }

    public BlockChainPriceServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
