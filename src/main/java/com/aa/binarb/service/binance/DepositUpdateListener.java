package com.aa.binarb.service.binance;

import com.aa.binarb.service.binance.dto.DepositHistoryObject;

public interface DepositUpdateListener {
    void onUpdate(DepositStatus status, DepositHistoryObject depositHistoryObject);
}
