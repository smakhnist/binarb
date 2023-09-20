package com.aa.binarb.service.binance;

import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.AccountInformationObject;
import com.aa.binarb.service.binance.dto.AllCoinsInformationObject;
import com.aa.binarb.service.binance.dto.CrossMarginDataObject;
import com.aa.binarb.service.binance.dto.DepositHistoryObject;
import com.aa.binarb.service.binance.dto.ExchangeInfoObject;
import com.aa.binarb.service.binance.dto.OrderResponse;
import com.aa.binarb.service.binance.dto.MarginTransferType;
import com.aa.binarb.service.binance.dto.MaxBorrowable;
import com.aa.binarb.service.binance.dto.OrderType;
import com.aa.binarb.service.binance.dto.LoanRepayRecords;
import com.aa.binarb.service.binance.dto.SideEffectType;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.ira.pure.execution.api.OrderSide;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.stream.Collectors;

@Disabled
public class BinanceDirectApiTestMain extends OnSpringBootTest {

    @Autowired
    private BinanceDirectApiService binanceDirectApiService;

    @Test
    @Disabled
    public void testWithdraw() {
//        WithdrawInitResponse response = binanceDirectApiService.requestWithdraw("test_id3", "BNB", "0xa1dD0138907840f5f48B26be6603B7E12FA851D6", 0.01);
        WithdrawHistoryObject withdrawHistoryObject = binanceDirectApiService.getWithdrawUpdate("test_id3");

        System.out.println(withdrawHistoryObject);

    }

    @Test
    @Disabled
    public void testMarginOrder() {
        long startTime = System.currentTimeMillis();
        OrderResponse marginOrder = binanceDirectApiService.marginOrder("CAKEBNB", OrderSide.SELL, OrderType.MARKET, null, 12.0, SideEffectType.MARGIN_BUY);
        long totalTime = System.currentTimeMillis() - startTime;

        System.out.println(String.format("Time ms:%s, time: %s", totalTime, (totalTime / 1000)));

        System.out.println(marginOrder);

    }

    @Test
    @Disabled
    public void testSpotOrder() {
        long startTime = System.currentTimeMillis();
        OrderResponse spotOrder = binanceDirectApiService.spotOrder("CAKEBNB", OrderSide.BUY, OrderType.MARKET, 2D, null);
        long totalTime = System.currentTimeMillis() - startTime;

        System.out.println(String.format("Time ms:%s, time: %s", totalTime, (totalTime / 1000)));

        System.out.println(spotOrder);

    }

    @Test
    @Disabled
    public void testLoan() {
        long resp = binanceDirectApiService.loan("CAKE", 0.1);
        System.out.println(resp);
    }

    @Test
    @Disabled
    public void testLoanRecords() {
        LoanRepayRecords loanRecords = binanceDirectApiService.loanRecords("CAKE", 143435939069L);
        System.out.println(loanRecords);
    }

    @Test
    @Disabled
    public void testRepay() {
        long resp = binanceDirectApiService.repay("EDU", 5);
        System.out.println(resp);
    }

    @Test
    @Disabled
    public void testRepayRecords() {
        LoanRepayRecords repayRecords = binanceDirectApiService.repayRecords("EDU", 142563085860L);
        System.out.println(repayRecords);
    }

    @Test
    @Disabled
    public void testTransferFromMargin() {
        long resp = binanceDirectApiService.marginTransferCoin("BUSD", 44.098, MarginTransferType.FROM_MARGIN_TO_MAIN);
        System.out.println(resp);
    }

    @Test
    @Disabled
    public void testTransferToMargin() {
        long resp = binanceDirectApiService.marginTransferCoin("CAKE", 10.045706211, MarginTransferType.FROM_MAIN_TO_MARGIN);
        System.out.println(resp);
    }


    @Test
    @Disabled
    public void testOpenAndCloseMarginOrder() {
        String pair = "MATICBUSD";
        OrderResponse marginOrderOpen = binanceDirectApiService.marginOrder(pair, OrderSide.SELL, OrderType.MARKET, null, 12.0, SideEffectType.MARGIN_BUY);

        OrderResponse marginOrderClose = binanceDirectApiService.marginOrder(pair, OrderSide.BUY, OrderType.MARKET, marginOrderOpen.getMarginBuyBorrowAmount(), null, SideEffectType.AUTO_REPAY);

        System.out.println(marginOrderOpen);
        System.out.println(marginOrderClose);

    }

    @Test
    @Disabled
    public void testDepositHistory() {
        DepositHistoryObject depositHistoryObject = binanceDirectApiService.getDepositUpdate("0x32b0b6a1f3c3e19bdfaa2ba3b412025913349aa54edfa14436d521ff8dec0d96");

        System.out.println(depositHistoryObject);
    }

    @Test
    @Disabled
    public void getLoanableData() {
        MaxBorrowable maxBorrowable = binanceDirectApiService.getMaxBorrowable("CHR");

        System.out.println(maxBorrowable);
    }

    @Test
    @Disabled
    public void testAccountInfo() {
        AccountInformationObject accountInformationObject = binanceDirectApiService.getAccountInfo();

        System.out.println(accountInformationObject);

    }

    @Test
    @Disabled
    public void testExchangeInfo() {
        ExchangeInfoObject exchangeInfoObject = binanceDirectApiService.getExchangeInfo();

        System.out.println(exchangeInfoObject);

    }

    @Test
    @Disabled
    public void testCrossMarginInfo() {
        List<CrossMarginDataObject>  crossMarginDataObjects = binanceDirectApiService.getCrossMarginInfo();
        List<CrossMarginDataObject> filtered = crossMarginDataObjects.stream().filter(crossMarginDataObject -> crossMarginDataObject.getCoin().equalsIgnoreCase("CAKE")).collect(Collectors.toList());
        System.out.println(filtered);

    }

    @Test
    @Disabled
    public void testCoins() {
        List<AllCoinsInformationObject> allCoinsInformationObject = binanceDirectApiService.getCoins();

        System.out.println(allCoinsInformationObject);

    }

}
