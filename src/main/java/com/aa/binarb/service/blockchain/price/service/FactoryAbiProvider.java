package com.aa.binarb.service.blockchain.price.service;

import com.aa.binarb.service.blockchain.price.service.abi.FactoryAbi;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import java.util.HashMap;
import java.util.Map;

public class FactoryAbiProvider {

    private final Credentials credentials;
    private final StaticGasProvider staticGasProvider;
    private final Web3j web3j;
    private final Map<String, FactoryAbi> factoryAbiMap = new HashMap<>();

    public FactoryAbiProvider(Web3j web3j, Credentials credentials, StaticGasProvider staticGasProvider) {
        this.web3j = web3j;
        this.credentials = credentials;
        this.staticGasProvider = staticGasProvider;
    }

    public FactoryAbi get(String factoryTokenId) {
        if (!factoryAbiMap.containsKey(factoryTokenId)) {
            FactoryAbi factoryAbi = FactoryAbi.load(factoryTokenId, web3j, credentials, staticGasProvider);
            factoryAbiMap.put(factoryTokenId, factoryAbi);
        }
        return factoryAbiMap.get(factoryTokenId);
    }
}
