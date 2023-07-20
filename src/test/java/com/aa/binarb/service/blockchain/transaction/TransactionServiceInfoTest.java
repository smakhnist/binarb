package com.aa.binarb.service.blockchain.transaction;

import com.aa.binarb.domain.transaction.TransactionReceiptResponse;
import com.aa.binarb.domain.transaction.TransactionReceiptStatus;
import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.binarb.service.blockchain.dto.SwapCoreInfo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;


@Disabled
public class TransactionServiceInfoTest extends OnSpringBootTest {

    @Autowired
    DefaultBlockchainTransactionInfoService defaultBlockchainTransactionInfoService;

    // Old transactions may not work on a not archive node

    private static final String TX_HASH_1 = "0xf37d230beda98eecd3434f848aa0232909aa8ec1ec0711f38ce4fa7f7a6cfe0d";
    private static final String TX_HASH_2 = "0x4b03f0166de54decc1437ae8682ae253ab0ba96e6b8c2b6b61fa3cfa40c66839";
    private static final String TX_HASH_3 = "0x79a960275ba379ff8dae2467a148b1485222c588cd2af8040cad2ccffe267d08";
    private static final String TX_HASH_4 = "0xfd28958dbe166de385ba5f25ec61fcf8c9b7b13215cd30ec8ee9b03f822b5a93";
    private static final String TX_HASH_5 = "0x081e14893ad3b4263e28f0eb207d84955687dd7b93937366d55829a972b127b1";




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

        assertEquals(swapCoreInfo.getFromValue(), 0.1, 0);
        assertEquals(swapCoreInfo.getToValue(), 0.0736, 0.001);

        assertEquals(swapCoreInfo.getFromSymbol(), "USDT");
        assertEquals(swapCoreInfo.getToSymbol(), "USDT");
    }

    @Test
    @Disabled
    public void testSwapInfo3() {
        TransactionReceiptResponse transactionReceiptResponse = defaultBlockchainTransactionInfoService.getTransactionReceiptResponse(TX_HASH_3);
        assertEquals(transactionReceiptResponse.getStatus(), TransactionReceiptStatus.FINISHED);

        SwapCoreInfo swapCoreInfo = defaultBlockchainTransactionInfoService.buildSwapCoreInfo(TX_HASH_3, transactionReceiptResponse, 500);

        assertEquals(swapCoreInfo.getFromValue(), 1, 0);
        assertEquals(swapCoreInfo.getToValue(), 0.00426, 1);

        assertEquals(swapCoreInfo.getFromSymbol(), "BUSD");
        assertEquals(swapCoreInfo.getToSymbol(), "WBNB");
    }

    @Test
    @Disabled
    public void testTransactionInfo1() {
        TransactionReceiptResponse transactionReceiptResponse = defaultBlockchainTransactionInfoService.getTransactionReceiptResponse(TX_HASH_4);
        SwapCoreInfo swapCoreInfo = defaultBlockchainTransactionInfoService.buildSwapCoreInfo(TX_HASH_4, transactionReceiptResponse, 500);

        assertEquals(swapCoreInfo.getFromSymbol(), "USDT");
        assertEquals(swapCoreInfo.getFromValue(), 351.39573999);
    }

    @Test
    @Disabled
    public void testTransactionInfo2() {
        TransactionReceiptResponse transactionReceiptResponse = defaultBlockchainTransactionInfoService.getTransactionReceiptResponse(TX_HASH_5);
        SwapCoreInfo swapCoreInfo = defaultBlockchainTransactionInfoService.buildSwapCoreInfo(TX_HASH_5, transactionReceiptResponse, 500);

        assertEquals(swapCoreInfo.getFromSymbol(), "Cake");
        assertEquals(swapCoreInfo.getFromValue(), 3.286404313);
    }




}
