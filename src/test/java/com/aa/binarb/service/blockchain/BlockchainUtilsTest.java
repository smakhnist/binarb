package com.aa.binarb.service.blockchain;

import com.aa.binarb.domain.DexInfo;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;

public class BlockchainUtilsTest {
    @Test
    public void testToWei() {
        Assertions.assertEquals(BlockchainUtils.toWei(0.3, 18), new BigInteger("300000000000000000"));
        Assertions.assertEquals(BlockchainUtils.toWei(2988.50348000205, 18), new BigInteger("2988503480002050000000"));
        Assertions.assertEquals(BlockchainUtils.toWei(7704146.250510421, 18), new BigInteger("7704146250510421000000000"));
    }

    @Test
    public void testToComputePoolAddress() {
        Assertions.assertEquals("0x6bbc40579ad1BBD243895cA0ACB086BB6300d636", BlockchainUtils.computePoolAddress("0x7130d2A12B9BCbFAe4f2634d864A1Ee1Ce3Ead9c", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", 500, DexInfo.PANCAKESWAP));

        Assertions.assertEquals("0x28dF0835942396B7a1b7aE1cd068728E6ddBbAfD", BlockchainUtils.computePoolAddress("0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", 500, DexInfo.UNISWAP));
    }
}
