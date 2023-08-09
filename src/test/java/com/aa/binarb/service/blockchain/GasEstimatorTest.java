package com.aa.binarb.service.blockchain;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.DexPair;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.junit.OnSpringBootTest;
import com.aa.dexrt.api.DexOfferLevel;
import com.aa.dexrt.api.DexPathItem;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Disabled
public class GasEstimatorTest extends OnSpringBootTest {

    @Autowired
    GasEstimator gasEstimator;

    @Test
    public void testGasUsd() {
        List<DexPathItem> path = new ArrayList<>();
        DexPathItem dexPathItem = new DexPathItem(new DexPair("USDTBNB", DexInfo.PANCAKESWAP), "0x55d398326f99059fF775485246999027B3197955", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", Arrays.asList("0x55d398326f99059fF775485246999027B3197955", "0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c"), Arrays.asList(500, 500));
        path.add(dexPathItem);

        double usd = gasEstimator.estimateGasUsd(path, 5);

        Assertions.assertEquals(0.2318, usd, 0.0001);
    }

    @Test
    public void testGasGwei() {
        List<DexPathItem> path = new ArrayList<>();
        DexPathItem dexPathItem = new DexPathItem(new DexPair("USDTBNB", DexInfo.PANCAKESWAP), "0x55d398326f99059fF775485246999027B3197955", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", Arrays.asList("0x55d398326f99059fF775485246999027B3197955", "0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c"), Arrays.asList(500, 500));
        path.add(dexPathItem);

        double gwei = gasEstimator.estimateGasGwei(path, 0.2318);

        Assertions.assertEquals(5, gwei, 0.01);
    }




}
