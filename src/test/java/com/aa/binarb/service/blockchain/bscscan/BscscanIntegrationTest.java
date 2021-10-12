package com.aa.binarb.service.blockchain.bscscan;

import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.binarb.service.blockchain.bscscan.dto.GetStatusResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.TransactionCoreInfo;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Disabled
public class BscscanIntegrationTest extends OnSpringBootTest {
    private static final String TRANSACTION_HASH = "0x608f9344478e83d9189a8a0390764731bb8b71249f67bc907410e270f7234931";

    @Autowired
    private BscscanService bscscanService;

    @Autowired
    private BscscanCoreInfoBuilder bscscanCoreInfoBuilder;

    @Test
    @Disabled
    public void test() {
        GetTransactionByHashResponse transactionByHashResponse = bscscanService.getTransactionByHash(TRANSACTION_HASH);
        GetTransactionReceiptResponse transactionReceiptResponse = bscscanService.getTransactionReceipt(TRANSACTION_HASH);
        GetStatusResponse statusResponse = bscscanService.getTransactionStatus(TRANSACTION_HASH);

        System.out.println(statusResponse);

        TransactionCoreInfo transactionCoreInfo = bscscanCoreInfoBuilder.build(transactionByHashResponse.getResult(), transactionReceiptResponse.getResult(), 0);

        System.out.println(transactionCoreInfo);
    }
}
