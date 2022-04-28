package com.aa.binarb.exception;

public class BlockChainCalculatePriceException  extends RuntimeException{
    public BlockChainCalculatePriceException(String message) {
        super(message);
    }

    public BlockChainCalculatePriceException(String message, Throwable cause) {
        super(message, cause);
    }
}
