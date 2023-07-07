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
}
