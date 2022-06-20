package com.aa.binarb.service.blockchain.abi.providers;

import com.aa.binarb.service.blockchain.abi.DexAbi;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import java.util.HashMap;
import java.util.Map;

public class DexAbiProvider {
    private final Credentials credentials;
    private final StaticGasProvider staticGasProvider;
    private final Web3j web3j;
    private final Map<String, DexAbi> dexAbiMap = new HashMap<>();

    public DexAbiProvider(Web3j web3j, Credentials credentials, StaticGasProvider staticGasProvider) {
        this.web3j = web3j;
        this.credentials = credentials;
        this.staticGasProvider = staticGasProvider;
    }

    public DexAbi get(String dexContractId) {
        if (!dexAbiMap.containsKey(dexContractId)) {
            DexAbi dexAbi = DexAbi.load(dexContractId, web3j, credentials, staticGasProvider);
            dexAbiMap.put(dexContractId, dexAbi);
        }
        return dexAbiMap.get(dexContractId);
    }
}
