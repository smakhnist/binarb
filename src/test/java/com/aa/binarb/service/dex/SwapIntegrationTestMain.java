package com.aa.binarb.service.dex;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.blockchain.BlockchainUtils;
import com.aa.binarb.service.blockchain.abi.DexRouterAbi;
import com.aa.binarb.service.blockchain.abi.providers.CoinAbiProvider;
import com.aa.binarb.service.blockchain.abi.providers.RouterAbiProvider;
import jnr.ffi.annotations.In;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.web3j.abi.datatypes.DynamicBytes;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.RawTransaction;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.protocol.core.methods.response.EthSendTransaction;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import java.math.BigInteger;

@Disabled
public class SwapIntegrationTestMain extends OffSpringBootTest {

    @Value("${blockchain.trading.node.url}")
    private String NODE_URL;

    @Value("${blockchain.trading.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.trading.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    @Value("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @Value("${binarb.transactions.gas.price}")
    private Integer GAS_PRICE;

    private Credentials credentials;

    private Web3j web3j;

    private RouterAbiProvider routerAbiProvider;
    private CoinAbiProvider coinAbiProvider;

    private StaticGasProvider staticGasProvider;

    private RawTransactionManager manager;

    private long nonce;


    @BeforeEach
    private void before() throws Exception{
        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));
        staticGasProvider = new StaticGasProvider(formatGasPrice(GAS_PRICE), BigInteger.valueOf(GAS_LIMIT));
        routerAbiProvider = new RouterAbiProvider(web3j, credentials, staticGasProvider);
        coinAbiProvider = new CoinAbiProvider(web3j, credentials, staticGasProvider);
        nonce = web3j.ethGetTransactionCount(credentials.getAddress(), DefaultBlockParameterName.LATEST).send().getTransactionCount().longValue();
        manager = new RawTransactionManager(web3j, credentials, 56);
    }


    @Test
    @Disabled
    public void testSwap() throws Exception {
        List<String> path = Arrays.asList("0xe9e7CEA3DedcA5984780Bafc599bD69ADd087D56", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c");
        List<Integer> fees = Arrays.asList(500);

        DexInfo dexInfo = DexInfo.UNISWAP;

        byte[] packedPath = BlockchainUtils.buildPackedPath(fees, path);

//        String approveData = coinAbiProvider.get("0xe9e7CEA3DedcA5984780Bafc599bD69ADd087D56").approve(dexInfo.getRouterTokenId(), BlockchainUtils.toWei(2, 18)).encodeFunctionCall();
//        String txHash = sendTransaction("0xe9e7CEA3DedcA5984780Bafc599bD69ADd087D56", approveData, BigInteger.ZERO, GAS_PRICE);
//        System.out.println(txHash);

        DexRouterAbi.ExactInputParams exactInputParams =  new DexRouterAbi.ExactInputParams(packedPath, credentials.getAddress(), BlockchainUtils.toWei(1, 18), BlockchainUtils.toWei(0.000004, 18));

        String data = routerAbiProvider.get(dexInfo.getRouterTokenId()).exactInput(exactInputParams, BigInteger.ZERO).encodeFunctionCall();


        String txHash = sendTransaction(dexInfo.getRouterTokenId(), data, BigInteger.ZERO, GAS_PRICE);
        System.out.println(txHash);
    }

    private String sendTransaction(String to, String data, BigInteger value, int gasPrice) throws Exception{
        RawTransaction rawTransaction = RawTransaction.createTransaction(BigInteger.valueOf(nonce), formatGasPrice(gasPrice), staticGasProvider.getGasLimit(), to, value, data);
        EthSendTransaction ethSendTransaction = manager.signAndSend(rawTransaction);
        return ethSendTransaction.getTransactionHash();
    }

    private BigInteger formatGasPrice(Integer gasPrice) {
        return BlockchainUtils.toWei(gasPrice, 9);
    }
}
