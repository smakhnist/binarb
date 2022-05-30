package com.aa.binarb.service.binance;

import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.binance.dto.WithdrawInitResponse;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Disabled
public class BinanceDirectApiTestMain extends OnSpringBootTest {

    @Autowired
    private BinanceDirectApiService binanceDirectApiService;

    @Test
    @Disabled
    public void testApi() {
        WithdrawInitResponse response = binanceDirectApiService.requestWithdraw("test_id1", "BNB", "0x60077D7354e570Fd69B68Ca47cE236cD655B99DD", 0.01);
        WithdrawHistoryObject withdrawHistoryObject = binanceDirectApiService.getWithdrawUpdate(response.getId());

        System.out.println(withdrawHistoryObject);

    }
}
