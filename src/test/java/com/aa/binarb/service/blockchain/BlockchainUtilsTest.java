package com.aa.binarb.service.blockchain;

import com.aa.binarb.domain.DexInfo;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;

public class BlockchainUtilsTest {

    @Test
    public void testPairFor() {
        String pairAddress = BlockchainUtils.pairFor("0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c",
                "0xe9e7cea3dedca5984780bafc599bd69add087d56", DexInfo.PANCAKESWAP);
        Assertions.assertEquals("0x58F876857a02D6762E0101bb5C46A8c1ED44Dc16", pairAddress);


        pairAddress = BlockchainUtils.pairFor("0xe9e7cea3dedca5984780bafc599bd69add087d56",
                "0x8ac76a51cc950d9822d68b83fe1ad97b32cd580d", DexInfo.PANCAKESWAP);
        Assertions.assertEquals("0x2354ef4DF11afacb85a5C7f98B624072ECcddbB1", pairAddress);

        pairAddress = BlockchainUtils.pairFor("0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c",
                "0x2170ed0880ac9a755fd29b2688956bd959f933f8", DexInfo.APESWAP);
        Assertions.assertEquals("0xA0C3Ef24414ED9C9B456740128d8E63D016A9e11", pairAddress);

        pairAddress = BlockchainUtils.pairFor("0x2170ed0880ac9a755fd29b2688956bd959f933f8",
                "0xbb4cdb9cbd36b01bd1cbaebf2de08d9173bc095c", DexInfo.BISWAP);
        Assertions.assertEquals("0x5bf6941f029424674bb93A43b79fc46bF4A67c21", pairAddress);
    }

    @Test
    public void testToWei() {
        Assertions.assertEquals(BlockchainUtils.toWei(0.3, 18), new BigInteger("300000000000000000"));
        Assertions.assertEquals(BlockchainUtils.toWei(2988.50348000205, 18), new BigInteger("2988503480002050000000"));
        Assertions.assertEquals(BlockchainUtils.toWei(7704146.250510421, 18), new BigInteger("7704146250510421000000000"));
    }
}
