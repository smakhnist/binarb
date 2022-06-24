package com.aa.binarb.service.binance;

import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.AccountInformationObject;
import com.aa.binarb.service.binance.dto.AllCoinsInformationObject;
import com.aa.binarb.service.binance.dto.DepositHistoryObject;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.binance.dto.WithdrawInitResponse;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

@Disabled
public class BinanceDirectApiTestMain extends OnSpringBootTest {

    @Autowired
    private BinanceDirectApiService binanceDirectApiService;

    @Test
    @Disabled
    public void testWithdraw() {
//        WithdrawInitResponse response = binanceDirectApiService.requestWithdraw("test_id1", "BNB", "0xa1dD0138907840f5f48B26be6603B7E12FA851D6", 0.1);
        WithdrawHistoryObject withdrawHistoryObject = binanceDirectApiService.getWithdrawUpdate("test_id1");

        System.out.println(withdrawHistoryObject);

    }
    @Test
    @Disabled
    public void testDepositHistory() {
        DepositHistoryObject depositHistoryObject = binanceDirectApiService.getDepositUpdate("0xa9dd42978755e4998e6410641701300af15c9077685bc5ca87cc28fc33d34050");

        System.out.println(depositHistoryObject);

    }

    @Test
    @Disabled
    public void testAccountInfo() {
        AccountInformationObject accountInformationObject = binanceDirectApiService.getAccountInfo();

        System.out.println(accountInformationObject);

    }

    @Test
    @Disabled
    public void testCoins() {
        List<AllCoinsInformationObject> allCoinsInformationObject = binanceDirectApiService.getCoins();

        System.out.println(allCoinsInformationObject);

    }

}
