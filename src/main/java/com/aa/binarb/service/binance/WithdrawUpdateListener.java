package com.aa.binarb.service.binance;

import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;

public interface WithdrawUpdateListener {
    void onUpdate(WithdrawStatus status, WithdrawHistoryObject withdrawHistoryObject);
}
