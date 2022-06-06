package com.aa.binarb.service.blockchain.transaction;

import com.aa.binarb.domain.transaction.TransactionReceiptResponse;
import com.aa.binarb.domain.transaction.TransactionReceiptStatus;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;


@Disabled
public class TransactionServiceInfoTest extends OnSpringBootTest {

    @Autowired
    DefaultBlockchainTransactionInfoService defaultBlockchainTransactionInfoService;

    // Old transactions may not work on a not archive node
    private static final String TX_HASH_1 = "0xa06db74827755158a8415e335e59a32517c0685bfdc5c8cf20bdedd24b553bf9";
    private static final String TX_HASH_2 = "0x72fd30ac6a2059d7bd66c26255553c072065ace6491dd34d8ee7a5262c91f5f4";

    @Test
    @Disabled
    public void testSwapInfo1() {
        TransactionReceiptResponse transactionReceiptResponse = defaultBlockchainTransactionInfoService.getTransactionReceiptResponse(TX_HASH_1);
        assertEquals(transactionReceiptResponse.getStatus(), TransactionReceiptStatus.ERROR);
    }

    @Test
    @Disabled
    public void testSwapInfo2() {
        TransactionReceiptResponse transactionReceiptResponse = defaultBlockchainTransactionInfoService.getTransactionReceiptResponse(TX_HASH_2);
        assertEquals(transactionReceiptResponse.getStatus(), TransactionReceiptStatus.FINISHED);

        SwapCoreInfo swapCoreInfo = defaultBlockchainTransactionInfoService.buildSwapCoreInfo(TX_HASH_2, transactionReceiptResponse, 500);

        assertEquals(swapCoreInfo.getFromValue(), 500, 0);
        assertEquals(swapCoreInfo.getToValue(), 1085, 1);

        assertEquals(swapCoreInfo.getFromSymbol(), "USDT");
        assertEquals(swapCoreInfo.getToSymbol(), "CHESS");
    }




}
