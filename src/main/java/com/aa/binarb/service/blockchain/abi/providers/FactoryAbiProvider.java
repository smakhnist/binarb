package com.aa.binarb.service.blockchain.abi.providers;

import com.aa.binarb.service.blockchain.abi.DexFactoryAbi;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import java.util.HashMap;
import java.util.Map;

public class FactoryAbiProvider {

    private final Credentials credentials;
    private final StaticGasProvider staticGasProvider;
    private final Web3j web3j;
    private final Map<String, DexFactoryAbi> factoryAbiMap = new HashMap<>();

    public FactoryAbiProvider(Web3j web3j, Credentials credentials, StaticGasProvider staticGasProvider) {
        this.web3j = web3j;
        this.credentials = credentials;
        this.staticGasProvider = staticGasProvider;
    }

    public DexFactoryAbi get(String factoryTokenId) {
        if (!factoryAbiMap.containsKey(factoryTokenId)) {
            DexFactoryAbi factoryAbi = DexFactoryAbi.load(factoryTokenId, web3j, credentials, staticGasProvider);
            factoryAbiMap.put(factoryTokenId, factoryAbi);
        }
        return factoryAbiMap.get(factoryTokenId);
    }
}
