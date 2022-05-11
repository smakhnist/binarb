package com.aa.binarb.service.blockchain.price.service.entities;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.web3j.crypto.Keys;

import java.math.BigInteger;

@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class Pair {

    String dexName;
    String token0;
    String token1;
    Reserves reserves;
    BigInteger updateBlockNumber;

    public String getPairId() {
        return buildPairId(dexName, token0, token1);
    }

    public static String buildPairId(String dexName, String token0, String token1) {
        return String.format("%s_%s_%s", dexName, Keys.toChecksumAddress(token0), Keys.toChecksumAddress(token1));
    }

}
