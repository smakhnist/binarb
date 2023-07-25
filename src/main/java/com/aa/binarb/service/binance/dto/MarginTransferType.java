package com.aa.binarb.service.binance.dto;

public enum MarginTransferType {
    FROM_MAIN_TO_MARGIN(1),
    FROM_MARGIN_TO_MAIN(2);

    private int num;

    MarginTransferType(int num) {
        this.num = num;
    }

    public int getNum() {
        return num;
    }
}
