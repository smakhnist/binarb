package com.aa.binarb.service.blockchain.transaction;

import com.aa.binarb.junit.OffSpringBootTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;


import java.io.IOException;


@SpringBootTest
public class TransactionServiceInfoTest  extends OffSpringBootTest {

    @Autowired
    Web3TransactionInfoService web3TransactionInfoService;

    private static final String TX_HASH = "0x6d39463b3aeda583cb43838b7380b30ffc73b60d61274a6fb99a42a6b6188443";

    @Test
    public void testTxInfo() throws IOException {

        web3TransactionInfoService.getSwapCoreInfo(TX_HASH, 200);

    }


}
