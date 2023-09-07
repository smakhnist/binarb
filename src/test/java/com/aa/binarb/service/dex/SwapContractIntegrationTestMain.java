package com.aa.binarb.service.dex;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.DexPair;
import com.aa.binarb.junit.OffSpringBootTest;
import com.aa.binarb.service.blockchain.BlockchainUtils;
import com.aa.binarb.service.blockchain.abi.SwapContractAbi;
import com.aa.dexrt.api.DexPathItem;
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
import org.web3j.utils.Numeric;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Disabled
public class SwapContractIntegrationTestMain extends OffSpringBootTest {

    @Value("${blockchain.trading.node.url}")
    private String NODE_URL;

    @Value("${blockchain.trading.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.trading.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    @Value("${blockchain.contract.address}")
    private String CONTRACT_ADDRESS;

    @Value("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @Value("${binarb.transactions.gas.price}")
    private Integer GAS_PRICE;

    private Credentials credentials;

    private Web3j web3j;

    private SwapContractAbi swapContractAbi;

    private StaticGasProvider staticGasProvider;

    private RawTransactionManager manager;

    private long nonce;


    @BeforeEach
    private void before() throws Exception{
        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));
        staticGasProvider = new StaticGasProvider(formatGasPrice(GAS_PRICE), BigInteger.valueOf(GAS_LIMIT));
        swapContractAbi = SwapContractAbi.load(CONTRACT_ADDRESS, web3j, credentials, staticGasProvider);
        nonce = web3j.ethGetTransactionCount(credentials.getAddress(), DefaultBlockParameterName.LATEST).send().getTransactionCount().longValue();
        manager = new RawTransactionManager(web3j, credentials, 56);
    }

    @Test
    @Disabled
    public void testWithdraw() throws Exception {
        String data = getSwapContractAbi().withdraw("0x55d398326f99059fF775485246999027B3197955", BlockchainUtils.toWei(10, 18)).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
        System.out.println(txHash);
    }

    @Test
    @Disabled
    public void testWithdrawAll() throws Exception {
        String data = getSwapContractAbi().withdrawAll("0x0000000000004946c0e9F43F4Dee607b0eF1fA1c").encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
        System.out.println(txHash);
    }

    @Test
    @Disabled
    public void testTransfer() throws Exception {
        String data = getSwapContractAbi().transfer("0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", "0x60077D7354e570Fd69B68Ca47cE236cD655B99DD", BlockchainUtils.toWei(0.001, 18)).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
        System.out.println(txHash);
    }


    @Test
    @Disabled
    public void testDeposit() throws Exception  {
        BigInteger amountWei =  BlockchainUtils.toWei(0.001, 18);
        String data = getSwapContractAbi().deposit(amountWei).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, amountWei, GAS_PRICE);
        System.out.println(txHash);
    }



    @Test
    @Disabled
    public void testSwap() throws Exception {

        List<DexPathItem> dexpathItems = new ArrayList<>();
        dexpathItems.add(new DexPathItem(new DexPair("USDTBNB", DexInfo.PANCAKESWAP), "0x55d398326f99059fF775485246999027B3197955", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", Arrays.asList("0x55d398326f99059fF775485246999027B3197955", "0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c"), Arrays.asList(500, 500)));

        List<String> pools = new ArrayList<>();
        List<String> path = new ArrayList<>();
        List<Integer> fees = new ArrayList<>();

        path.add(dexpathItems.get(0).getTokensPath().get(0));

        for (DexPathItem dexPathItem : dexpathItems) {
            for (int i = 0; i < dexPathItem.getTokensPath().size() - 1; i++) {
                String poolTokenId = BlockchainUtils.computePoolAddress(dexPathItem.getTokensPath().get(i), dexPathItem.getTokensPath().get(i + 1), dexPathItem.getFees().get(i), dexPathItem.getDexPair().getDex());
                pools.add(poolTokenId);
                path.add(dexPathItem.getTokensPath().get(i + 1));
                fees.add(dexPathItem.getFees().get(i));

            }
        }

        String packedPath = BlockchainUtils.buildPackedPath(fees, path);

        BigInteger amountIn = BlockchainUtils.toWei(0.05, 18);
        BigInteger amountOutMin = BlockchainUtils.toWei(0.00002, 18);

        String data = getSwapContractAbi().s1(amountIn,
                amountOutMin, pools, Numeric.hexStringToByteArray(packedPath)).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
        System.out.println(txHash);
    }

    @Test
    @Disabled
    public void testSwapWithChi() throws Exception {
        List<DexPathItem> dexpathItems = new ArrayList<>();
        dexpathItems.add(new DexPathItem(new DexPair("USDTBNB", DexInfo.PANCAKESWAP), "0x55d398326f99059fF775485246999027B3197955", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", Arrays.asList("0x55d398326f99059fF775485246999027B3197955", "0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c"), Arrays.asList(500, 500)));

        List<String> pools = new ArrayList<>();
        List<String> path = new ArrayList<>();
        List<Integer> fees = new ArrayList<>();

        path.add(dexpathItems.get(0).getTokensPath().get(0));

        for (DexPathItem dexPathItem : dexpathItems) {
            for (int i = 0; i < dexPathItem.getTokensPath().size() - 1; i++) {
                String poolTokenId = BlockchainUtils.computePoolAddress(dexPathItem.getTokensPath().get(i), dexPathItem.getTokensPath().get(i + 1), dexPathItem.getFees().get(i), dexPathItem.getDexPair().getDex());
                pools.add(poolTokenId);
                path.add(dexPathItem.getTokensPath().get(i + 1));
                fees.add(dexPathItem.getFees().get(i));

            }
        }

        String packedPath = BlockchainUtils.buildPackedPath(fees, path);

        BigInteger amountIn = BlockchainUtils.toWei(0.05, 18);
        BigInteger amountOutMin = BlockchainUtils.toWei(0.00002, 18);

        String data = getSwapContractAbi().s2(amountIn,
                amountOutMin, pools, Numeric.hexStringToByteArray(packedPath)).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
        System.out.println(txHash);
    }
//
    @Test
    @Disabled
    public void testSwapMultiDex() throws Exception {
        // USDT - BTC - BNB - USDT (PANCAKE - UNISWAP)
        List<DexPathItem> dexpathItems = new ArrayList<>();
        dexpathItems.add(new DexPathItem(new DexPair("USDTBNB", DexInfo.PANCAKESWAP), "0x55d398326f99059fF775485246999027B3197955", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", Arrays.asList("0x55d398326f99059fF775485246999027B3197955", "0x7130d2a12b9bcbfae4f2634d864a1ee1ce3ead9c", "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c"), Arrays.asList(500, 500)));

        dexpathItems.add(new DexPathItem(new DexPair("BNBUSDT", DexInfo.UNISWAP), "0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", "0x55d398326f99059fF775485246999027B3197955", Arrays.asList("0xbb4CdB9CBd36B01bD1cBaEBF2De08d9173bc095c", "0x55d398326f99059fF775485246999027B3197955"), Arrays.asList(500)));

        List<String> pools = new ArrayList<>();
        List<String> path = new ArrayList<>();
        List<Integer> fees = new ArrayList<>();

        path.add(dexpathItems.get(0).getTokensPath().get(0));

        for (DexPathItem dexPathItem : dexpathItems) {
            for (int i = 0; i < dexPathItem.getTokensPath().size() - 1; i++) {
                String poolTokenId = BlockchainUtils.computePoolAddress(dexPathItem.getTokensPath().get(i), dexPathItem.getTokensPath().get(i + 1), dexPathItem.getFees().get(i), dexPathItem.getDexPair().getDex());
                pools.add(poolTokenId);
                path.add(dexPathItem.getTokensPath().get(i + 1));
                fees.add(dexPathItem.getFees().get(i));

            }
        }

        String packedPath = BlockchainUtils.buildPackedPath(fees, path);

        BigInteger amountIn = BlockchainUtils.toWei(0.05, 18);
        BigInteger amountOutMin = BlockchainUtils.toWei(0.00002, 18);

        String data = getSwapContractAbi().s2(amountIn,
                amountOutMin, pools, Numeric.hexStringToByteArray(packedPath)).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);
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

    private SwapContractAbi getSwapContractAbi() {
        return SwapContractAbi.load(CONTRACT_ADDRESS, web3j, credentials, staticGasProvider);
    }
}
