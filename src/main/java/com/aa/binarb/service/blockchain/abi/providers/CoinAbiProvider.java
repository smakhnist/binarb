package com.aa.binarb.service.blockchain.abi.providers;

import com.aa.binarb.service.blockchain.abi.CoinAbi;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import java.util.HashMap;
import java.util.Map;

public class CoinAbiProvider {
    private final Credentials credentials;
    private final StaticGasProvider staticGasProvider;
    private final Web3j web3j;
    private final Map<String, CoinAbi> coinAbiMap = new HashMap<>();

    public CoinAbiProvider(Web3j web3j, Credentials credentials, StaticGasProvider staticGasProvider) {
        this.web3j = web3j;
        this.credentials = credentials;
        this.staticGasProvider = staticGasProvider;
    }

    public CoinAbi get(String tokenId) {
        if (!coinAbiMap.containsKey(tokenId)) {
            CoinAbi coinAbi = CoinAbi.load(tokenId, web3j, credentials, staticGasProvider);
            coinAbiMap.put(tokenId, coinAbi);
        }
        return coinAbiMap.get(tokenId);
    }
}
