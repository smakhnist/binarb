package com.aa.binarb.service.blockchain.price.service;

import com.aa.binarb.service.blockchain.price.service.abi.PairAbi;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import java.util.HashMap;
import java.util.Map;

public class PairAbiProvider {

    private final Credentials credentials;
    private final StaticGasProvider staticGasProvider;
    private final Web3j web3j;
    private final Map<String, PairAbi> pairAbiMap = new HashMap<>();

    public PairAbiProvider(Web3j web3j, Credentials credentials, StaticGasProvider staticGasProvider) {
        this.web3j = web3j;
        this.credentials = credentials;
        this.staticGasProvider = staticGasProvider;
    }

    public PairAbi get(String pairTokenId) {
        if (!pairAbiMap.containsKey(pairTokenId)) {
            PairAbi pairAbi = PairAbi.load(pairTokenId, web3j, credentials, staticGasProvider);
            //pairAbi.setDefaultBlockParameter(DefaultBlockParameterName.PENDING);
            pairAbiMap.put(pairTokenId, pairAbi);
        }
        return pairAbiMap.get(pairTokenId);
    }
}
