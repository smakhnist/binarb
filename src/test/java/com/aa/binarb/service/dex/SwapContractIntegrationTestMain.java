package com.aa.binarb.service.dex;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.blockchain.BlockchainUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.RawTransaction;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.gas.StaticGasProvider;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Disabled
public class SwapContractIntegrationTestMain extends OffSpringBootTest {
//
//    @Value("${blockchain.trading.node.url}")
//    private String NODE_URL;
//
//    @Value("${blockchain.trading.node.authorization.login}")
//    private String NODE_AUTHORIZATION_LOGIN;
//
//    @Value("${blockchain.trading.node.authorization.password}")
//    private String NODE_AUTHORIZATION_PASSWORD;
//
//    @Value("${blockchain.node.wallet.private.key}")
//    private String WALLET_PRIVATE_KEY;
//
//    @Value("${blockchain.node.contract.address}")
//    private String CONTRACT_ADDRESS;
//
//    @Value("${binarb.transactions.gas.limit}")
//    private Integer GAS_LIMIT;
//
//    @Value("${binarb.transactions.gas.price}")
//    private Integer GAS_PRICE;
//
//    private Credentials credentials;
//
//    private Web3j web3j;
//
//    private SwapContractAbi swapContractAbi;
//
//    private StaticGasProvider staticGasProvider;
//
//    private RawTransactionManager manager;
//
//    private long nonce;
//
//
//    @BeforeEach
//    private void before() throws Exception{
//        credentials = Credentials.create(WALLET_PRIVATE_KEY);
//        web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));
//        staticGasProvider = new StaticGasProvider(formatGasPrice(GAS_PRICE), BigInteger.valueOf(GAS_LIMIT));
//        swapContractAbi = SwapContractAbi.load(CONTRACT_ADDRESS, web3j, credentials, staticGasProvider);
//        nonce = web3j.ethGetTransactionCount(credentials.getAddress(), DefaultBlockParameterName.LATEST).send().getTransactionCount().longValue();
//        manager = new RawTransactionManager(web3j, credentials, 56);
//    }
//
//    @Test
//    @Disabled
//    public void testWithdraw() throws Exception {
//        String data = getSwapContractAbi().withdraw("0xe9e7CEA3DedcA5984780Bafc599bD69ADd087D56", BlockchainUtils.toWei(200, 18)).encodeFunctionCall();
//        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
//        System.out.println(txHash);
//    }
//
//    @Test
//    @Disabled
//    public void testWithdrawAll() throws Exception {
//        String data = getSwapContractAbi().withdrawAll("0x0000000000004946c0e9F43F4Dee607b0eF1fA1c").encodeFunctionCall();
//        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
//        System.out.println(txHash);
//    }
//
//    @Test
//    @Disabled
//    public void testTransfer() throws Exception {
//        String data = getSwapContractAbi().transfer("0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", "0x60077D7354e570Fd69B68Ca47cE236cD655B99DD", BlockchainUtils.toWei(0.001, 18)).encodeFunctionCall();
//        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
//        System.out.println(txHash);
//    }
//
//
//    @Test
//    @Disabled
//    public void testSwap() throws Exception {
//        List<String> path = Arrays.asList("0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", "0xe9e7CEA3DedcA5984780Bafc599bD69ADd087D56");
//        DexInfo dexInfo = DexInfo.PANCAKESWAP;
//        List<String> pairs = new ArrayList<>();
//
//        List<BigInteger> fees = new ArrayList<>();
//        List<BigInteger> feesBase = new ArrayList<>();
//
//        for (int i = 0; i < path.size() - 1; i++) {
//            pairs.add(BlockchainUtils.pairFor(path.get(i), path.get(i + 1), dexInfo));
//            fees.add(BigInteger.valueOf(dexInfo.getDexInfoDefaultCommissions().getDexFeeValue()));
//            feesBase.add(BigInteger.valueOf(dexInfo.getDexInfoDefaultCommissions().getDexFeeBase()));
//        }
//
//        String data = getSwapContractAbi().s(BlockchainUtils.toWei(0.001, 18),
//                BlockchainUtils.toWei(0.2, 18), path, pairs, fees, feesBase).encodeFunctionCall();
//        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
//        System.out.println(txHash);
//    }
//
//    @Test
//    @Disabled
//    public void testSwapWithChi() throws Exception {
//        List<String> path = Arrays.asList("0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", "0xe9e7CEA3DedcA5984780Bafc599bD69ADd087D56");
//        DexInfo dexInfo = DexInfo.PANCAKESWAP;
//        List<String> pairs = new ArrayList<>();
//
//        List<BigInteger> fees = new ArrayList<>();
//        List<BigInteger> feesBase = new ArrayList<>();
//
//        for (int i = 0; i < path.size() - 1; i++) {
//            pairs.add(BlockchainUtils.pairFor(path.get(i), path.get(i + 1), dexInfo));
//            fees.add(BigInteger.valueOf(dexInfo.getDexInfoDefaultCommissions().getDexFeeValue()));
//            feesBase.add(BigInteger.valueOf(dexInfo.getDexInfoDefaultCommissions().getDexFeeBase()));
//        }
//
//        String data = getSwapContractAbi().sCH(BlockchainUtils.toWei(0.001, 18),
//                BlockchainUtils.toWei(0.2, 18), path, pairs, fees, feesBase).encodeFunctionCall();
//        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
//        System.out.println(txHash);
//    }
//
//    @Test
//    @Disabled
//    public void testSwapMultiDex() throws Exception {
//        // BNB - BUSD - BNB (PANCAKE - APESWAP)
//        List<String> path = Arrays.asList("0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", "0xe9e7CEA3DedcA5984780Bafc599bD69ADd087D56", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c");
//        List<DexInfo> dexInfos = Arrays.asList(DexInfo.PANCAKESWAP, DexInfo.APESWAP);
//        List<String> pairs = new ArrayList<>();
//
//        List<BigInteger> fees = new ArrayList<>();
//        List<BigInteger> feesBase = new ArrayList<>();
//
//        for (int i = 0; i < path.size() - 1; i++) {
//            pairs.add(BlockchainUtils.pairFor(path.get(i), path.get(i + 1), dexInfos.get(i)));
//            fees.add(BigInteger.valueOf(dexInfos.get(i).getDexInfoDefaultCommissions().getDexFeeValue()));
//            feesBase.add(BigInteger.valueOf(dexInfos.get(i).getDexInfoDefaultCommissions().getDexFeeValue()));
//        }
//
//        String data = getSwapContractAbi().sCH(BlockchainUtils.toWei(0.001, 18),
//                BlockchainUtils.toWei(0.0008, 18), path, pairs, fees, feesBase).encodeFunctionCall();
//        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
//        System.out.println(txHash);
//    }
//
//
//
//    private String sendTransaction(String to, String data, BigInteger value, int gasPrice) throws Exception{
//        RawTransaction rawTransaction = RawTransaction.createTransaction(BigInteger.valueOf(nonce), formatGasPrice(gasPrice), staticGasProvider.getGasLimit(), to, value, data);
//        EthSendTransaction ethSendTransaction = manager.signAndSend(rawTransaction);
//        return ethSendTransaction.getTransactionHash();
//    }
//
//    private BigInteger formatGasPrice(Integer gasPrice) {
//        return BlockchainUtils.toWei(gasPrice, 9);
//    }
//
//    private SwapContractAbi getSwapContractAbi() {
//        return SwapContractAbi.load(CONTRACT_ADDRESS, web3j, credentials, staticGasProvider);
//    }
}
