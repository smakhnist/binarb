package com.aa.binarb.service.blockchain.abi.providers;

import com.aa.binarb.service.blockchain.abi.DexRouterAbi;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import java.util.HashMap;
import java.util.Map;

public class RouterAbiProvider {
    private final Credentials credentials;
    private final StaticGasProvider staticGasProvider;
    private final Web3j web3j;
    private final Map<String, DexRouterAbi> routerAbiMap = new HashMap<>();

    public RouterAbiProvider(Web3j web3j, Credentials credentials, StaticGasProvider staticGasProvider) {
        this.web3j = web3j;
        this.credentials = credentials;
        this.staticGasProvider = staticGasProvider;
    }

    public DexRouterAbi get(String routerTokenId) {
        if (!routerAbiMap.containsKey(routerTokenId)) {
            DexRouterAbi routerAbi = DexRouterAbi.load(routerTokenId, web3j, credentials, staticGasProvider);
            routerAbiMap.put(routerTokenId, routerAbi);
        }
        return routerAbiMap.get(routerTokenId);
    }
}
