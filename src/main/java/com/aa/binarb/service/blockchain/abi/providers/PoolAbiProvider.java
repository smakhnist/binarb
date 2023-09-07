package com.aa.binarb.service.blockchain.abi.providers;

import com.aa.dexrt.service.blockchain.abi.PoolAbi;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import java.util.HashMap;
import java.util.Map;

public class PoolAbiProvider {
    private final Credentials credentials;
    private final StaticGasProvider staticGasProvider;
    private final Web3j web3j;
    private final Map<String, PoolAbi> poolAbiMap = new HashMap<>();

    public PoolAbiProvider(Web3j web3j, Credentials credentials, StaticGasProvider staticGasProvider) {
        this.web3j = web3j;
        this.credentials = credentials;
        this.staticGasProvider = staticGasProvider;
    }

    public PoolAbi get(String poolTokenId) {
        if (!poolAbiMap.containsKey(poolTokenId)) {
            PoolAbi poolAbi = PoolAbi.load(poolTokenId, web3j, credentials, staticGasProvider);
            poolAbiMap.put(poolTokenId, poolAbi);
        }
        return poolAbiMap.get(poolTokenId);
    }
}
