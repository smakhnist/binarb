package com.aa.binarb.service.dex;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.binarb.service.blockchain.BlockchainDexService;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.blockchain.dto.TransferResponse;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

;


@Disabled
public class DEXServiceIntegrationTest extends OnSpringBootTest {

    @Autowired
    BlockchainDexService blockchainDexService;


    @Test
    @Disabled
    public void testSwap() {
        List<String> path  = new ArrayList<String>(Arrays.asList("0x55d398326f99059fF775485246999027B3197955",
                "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c",
                "0x0E09FaBB73Bd3Ade0a17ECC321fD13a19e81cE82"));

        SwapResponse swapResponse = blockchainDexService.swapSingleDex(path.get(0), path.get(path.size() - 1), 1, 0.16, DexInfo.BISWAP, path, 0);

        System.out.println(swapResponse);
    }

    @Test
    @Disabled
    public void testSwapV3() {
        List<String> path  = new ArrayList<String>(Arrays.asList("0x0E09FaBB73Bd3Ade0a17ECC321fD13a19e81cE82",
                "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c",
                "0x55d398326f99059fF775485246999027B3197955"));

        SwapResponse swapResponse = blockchainDexService.swapSingleDex(path.get(0), path.get(path.size() - 1), 1, 0.16, DexInfo.BISWAP, path, 3);

        System.out.println(swapResponse);
    }

    @Test
    @Disabled
    public void transferTest() {
        TransferResponse transferResponse = blockchainDexService.transferByContract("0xa1dD0138907840f5f48B26be6603B7E12FA851D6",
                "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", 0.01);

        System.out.println(transferResponse);
    }


}
