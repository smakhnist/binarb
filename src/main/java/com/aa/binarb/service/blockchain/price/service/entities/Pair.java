package com.aa.binarb.service.blockchain.price.service.entities;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.web3j.crypto.Keys;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class Pair {

    String dexName;
    String token0;
    String token1;
    @EqualsAndHashCode.Exclude Reserves reserves;
    @EqualsAndHashCode.Exclude BigInteger updateBlockNumber;

    private static final Map<String, String> tokenToChecksum = new HashMap<>();

    public String getPairId() {
        return buildPairId(dexName, token0, token1);
    }

    public static String buildPairId(String dexName, String token0, String token1) {
        return dexName + "_" +
                getTokenChecksum(token0) + "_" +
                getTokenChecksum(token1);
    }

    private static String getTokenChecksum(String tokenAddress) {
        if (!tokenToChecksum.containsKey(tokenAddress)) {
            tokenToChecksum.put(tokenAddress, Keys.toChecksumAddress(tokenAddress));
        }
        return tokenToChecksum.get(tokenAddress);
    }

}
