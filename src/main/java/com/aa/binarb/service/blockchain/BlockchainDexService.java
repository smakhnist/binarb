package com.aa.binarb.service.blockchain;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicLong;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.transaction.TransactionReceiptResponse;
import com.aa.binarb.service.blockchain.abi.SwapContractAbi;
import com.aa.binarb.service.blockchain.abi.providers.CoinAbiProvider;
import com.aa.binarb.service.blockchain.abi.providers.PoolAbiProvider;
import com.aa.binarb.service.blockchain.dto.DepositContractResponse;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.blockchain.dto.TokenInfo;
import com.aa.binarb.service.blockchain.dto.TransferResponse;
import com.aa.binarb.service.blockchain.transaction.BlockchainTransactionInfoService;
import com.aa.binarb.util.ThreadUtil;
import com.aa.dexrt.api.DexPathItem;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.ObjectUtils;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.RawTransaction;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.tuples.generated.Tuple7;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.utils.Numeric;

;

@Service
@RequiredArgsConstructor
@Slf4j
public class BlockchainDexService {
    private final BlockchainTransactionInfoService blockchainTransactionInfoService;
    private Web3j web3j;
    private Credentials credentials;
    private StaticGasProvider staticGasProvider;
    private RawTransactionManager manager;

    private final TokenInfoService tokenInfoService;
    private final RestCaller restCaller;

    private final Map<String, RawTransactionManager> additionalNodes = new HashMap<>();
    private final Map<String, ThreadPoolExecutor> additionalNodesExecutors = new HashMap<>();
    private final ExecutorService transactionsExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService gasIncreaserExecutor = Executors.newSingleThreadExecutor();
    private CoinAbiProvider coinAbiProvider;
    private PoolAbiProvider poolAbiProvider;
    private final AtomicLong nonce = new AtomicLong();

    private final int CHECK_NONCE_PERIOD = 60000;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Value("${blockchain.trading.node.url}")
    private String NODE_URL;

    @Value("#{${blockchain.additional.swap.nodes:{}}}")
    private List<Map<String, String>> ADDITIONAL_NODES_URL;

    @ReloadableValue("${blockchain.trading.increase.gas.ms}")
    private Long INCREASE_GAS_MS;

    @ReloadableValue("${blockchain.trading.increase.gas.repeat.ms}")
    private Long INCREASE_GAS_REPEAT_MS;

    @Value("${blockchain.trading.increase.gas.max.transactions.parse.ms:15000}")
    private Long INCREASE_GAS_MAX_TRANSACTIONS_PARSE_MS;

    @Value("${blockchain.trading.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.trading.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    @Value("${blockchain.contract.address}")
    private String CONTRACT_ADDRESS;

    @ReloadableValue("${blockchain.node.contract.use.chi}")
    private boolean USE_CHI;

    @ReloadableValue("${blockchain.node.contract.use.price.tick}")
    private boolean USE_PRICE_TICK;

    @ReloadableValue("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @ReloadableValue("${binarb.transactions.gas.price}")
    private Integer GAS_PRICE;

    // after reloadable values inited
    @EventListener
    public void handleContextRefresh(ContextRefreshedEvent event) {
        log.info("Init Blockchain dex service");
        web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));
        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        manager = new RawTransactionManager(web3j, credentials, 56);
        staticGasProvider = new StaticGasProvider(formatGasPrice(GAS_PRICE), BigInteger.valueOf(GAS_LIMIT));
        coinAbiProvider = new CoinAbiProvider(web3j, credentials, staticGasProvider);
        poolAbiProvider = new PoolAbiProvider(web3j, credentials, staticGasProvider);

        for (Map<String, String> additionalNode : ADDITIONAL_NODES_URL) {
            String nodeUrl = additionalNode.get("url");
            String login = additionalNode.get("login");
            String password = additionalNode.get("password");
            Web3j web3j = Web3j.build(BlockchainUtils.getWeb3jService(nodeUrl, login, password));
            additionalNodes.put(nodeUrl, new RawTransactionManager(web3j, credentials, 56));
            additionalNodesExecutors.put(nodeUrl, ThreadUtil.newSingleThreadExecutorExposed());
        }

        try {
            nonce.set(getActualNonce());
        } catch (Exception e) {
            log.error("Failed to get nonce on start", e);
            throw new IllegalStateException("Failed to get nonce on start", e);
        }
    }

    // if nonce was increased outside of the binarb
    @Scheduled(fixedDelay = CHECK_NONCE_PERIOD, initialDelay = CHECK_NONCE_PERIOD)
    private void updateNonce() {
        try {
            long actualNonce = getActualNonce();
            long nonceValue = nonce.get();
            if (nonceValue < actualNonce) {
                log.warn("Scheduled nonce validation task determined presumable mismatch of nonce value: {} and actualNonce value: {}", nonceValue, actualNonce);
                synchronized (nonce) { // doing additional blocking check and now sync the getActualNonce() call and getNonceAndIncrement() / reduceNonce() methods
                    long actualNonceConfirm = getActualNonce();
                    if (nonce.get() < actualNonceConfirm) {
                        log.info("Sync call validation confirms actual actualNonce is {}, updating current nonce {}", actualNonceConfirm, nonce);
                        nonce.set(actualNonceConfirm);
                    } else {
                        log.info("Never mind. Synchronized confirmation call confirms nonce is {}", actualNonce);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Failed to get actual nonce", e);
        }
    }

    public SwapResponse swap(double amountIn, Double minAmountOut, List<DexPathItem> path, double gasPrice) {
        List<String> pools = new ArrayList<>();
        List<Integer> fees = new ArrayList<>();
        List<String> tokensPath = new ArrayList<>();

        tokensPath.add(path.get(0).getTokensPath().get(0));

        for (DexPathItem dexPathItem : path) {
            for (int i = 0; i < dexPathItem.getTokensPath().size() - 1; i++) {
                int fee = dexPathItem.getFees().get(i);
                String poolTokenId = BlockchainUtils.computePoolAddress(dexPathItem.getTokensPath().get(i), dexPathItem.getTokensPath().get(i + 1), fee, dexPathItem.getDexPair().getDex());
                pools.add(poolTokenId);
                tokensPath.add(dexPathItem.getTokensPath().get(i + 1));
                fees.add(fee);
            }
        }

        String tokenFrom = tokensPath.get(0);
        String tokenTo = tokensPath.get(tokensPath.size() - 1);

        return callSwap(tokenFrom, tokenTo, amountIn, minAmountOut, gasPrice, tokensPath, pools, fees);
    }

    @Deprecated
    public SwapResponse swapSingleDex(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, DexInfo dexInfo, List<String> path, List<Integer> fees, int gasPrice) {
        List<String> pools = new ArrayList<>();

        for (int i = 0; i < path.size() - 1; i++) {
            String poolTokenId = BlockchainUtils.computePoolAddress(path.get(i), path.get(i + 1), fees.get(i), dexInfo);
            pools.add(poolTokenId);
        }
        return callSwap(tokenFrom, tokenTo, amountIn, minAmountOut, gasPrice, path, pools, fees);
    }

    private SwapResponse callSwap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, double gasPrice,
                                  List<String> path, List<String> pools, List<Integer> fees) {

        // in tests with small amounts, minAmountOut can be less than zero
        if (minAmountOut < 0) {
            minAmountOut = 0.0;
        }

        SwapResponse swapResponse = new SwapResponse();
        swapResponse.setRequestTime(NtpDateProvider.getAsDate());

        TokenInfo tokenInfoFrom = tokenInfoService.getTokenInfo(tokenFrom);
        TokenInfo tokenInfoTo = tokenInfoService.getTokenInfo(tokenTo);

        log.info("Start swap from {} to {}. amountIn: {}, minAmountOut: {}, path: {}", tokenInfoFrom.getSymbol(), tokenInfoTo.getSymbol(), amountIn, minAmountOut, path);

        BigInteger amountInWei = BlockchainUtils.toWei(amountIn, tokenInfoFrom.getDecimals());
        BigInteger amountOutWei = BlockchainUtils.toWei(minAmountOut, tokenInfoTo.getDecimals());

        SwapContractAbi swapContractAbi = getSwapContractAbi();

        String txHash;
        String data;

        byte[] packedPathBytes = Numeric.hexStringToByteArray(BlockchainUtils.buildPackedPath(fees, path));
        List<BigInteger> priceTicks = new ArrayList<>();
        if (USE_PRICE_TICK) {
            for (String pool : pools) {
                try {
                    Tuple7<BigInteger, BigInteger, BigInteger, BigInteger, BigInteger, BigInteger, Boolean> slot0 = poolAbiProvider.get(pool).slot0().send();
                    priceTicks.add(slot0.component2());
                } catch (Exception e) {
                    throw new RuntimeException("Failed to get slot0 for pool " + pool, e);
                }
            }
        }
        if (USE_CHI) {
            if (USE_PRICE_TICK) {
                data = swapContractAbi.s3(amountInWei, amountOutWei, pools, packedPathBytes, priceTicks).encodeFunctionCall();
            }else {
                data = swapContractAbi.s2(amountInWei, amountOutWei, pools, packedPathBytes).encodeFunctionCall();
            }
        } else {
            if (USE_PRICE_TICK) {
                data = swapContractAbi.s4(amountInWei, amountOutWei, pools, packedPathBytes, priceTicks).encodeFunctionCall();
            } else {
                data = swapContractAbi.s1(amountInWei, amountOutWei, pools, packedPathBytes).encodeFunctionCall();
            }
        }

        txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, gasPrice, true);
        swapResponse.setTransactionHash(txHash);
        swapResponse.setPath(path);
        swapResponse.setResponseTime(NtpDateProvider.getAsDate());
        return swapResponse;
    }

    public TransferResponse transfer(String recipient, String tokenId, double amount) {
        TokenInfo tokenInfo = tokenInfoService.getTokenInfo(tokenId);
        BigInteger amountWei = BlockchainUtils.toWei(amount, tokenInfo.getDecimals());

        String txHash;

        if (isBnb(tokenId)) {
            txHash = sendTransaction(recipient, "", amountWei, GAS_PRICE, false);
        } else {
            String data = coinAbiProvider.get(tokenId).transfer(recipient, amountWei).encodeFunctionCall();
            txHash = sendTransaction(tokenId, data, BigInteger.ZERO, GAS_PRICE, false);
        }

        return new TransferResponse(txHash);
    }

    public TransferResponse transferByContract(String recipient, String tokenId, double amount) {
        TokenInfo tokenInfo = tokenInfoService.getTokenInfo(tokenId);
        BigInteger amountWei = BlockchainUtils.toWei(amount, tokenInfo.getDecimals());

        SwapContractAbi swapContractAbi = getSwapContractAbi();
        String data = swapContractAbi.transfer(tokenId, recipient, amountWei).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE, false);

        return new TransferResponse(txHash);
    }

    public DepositContractResponse depositContract(double amount) {
        TokenInfo tokenInfo = tokenInfoService.getTokenInfo(ConfigurationConstants.BNB_ADDRESS);
        BigInteger amountWei = BlockchainUtils.toWei(amount, tokenInfo.getDecimals());
        SwapContractAbi swapContractAbi = getSwapContractAbi();

        String data = swapContractAbi.deposit(amountWei).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, amountWei, GAS_PRICE, false);

        return new DepositContractResponse(txHash);
    }

    private String sendTransaction(String to, String data, BigInteger value, double gasPrice, boolean swapTransaction) {
        long nonce = getNonceAndIncrement();
        log.info("Send transaction with nonce {}", nonce);
        RawTransaction rawTransaction = RawTransaction.createTransaction(BigInteger.valueOf(nonce), formatGasPrice(gasPrice), staticGasProvider.getGasLimit(), to, value, data);
        EthSendTransaction ethSendTransaction;
        Future<EthSendTransaction> ethSendTransactionFuture = transactionsExecutor.submit(() -> {
            try {
                return manager.signAndSend(rawTransaction);
            }
            catch (Exception e) {
                throw new Exception(String.format("Failed to send raw transaction %s", rawTransaction), e);
            }
        });

        if (swapTransaction) {
            sendToAdditionalNodes(rawTransaction);
        }

        try {
            ethSendTransaction = ethSendTransactionFuture.get();
        } catch (Exception e) {
            nonce = decrementNonce();
            log.info("Nonce decremented due to signAndSend transaction exception. Nonce is {} now", nonce);
            throw new RuntimeException(String.format("Failed to send raw transaction %s", rawTransaction), e);
        }

        if (!ObjectUtils.isEmpty(ethSendTransaction.getTransactionHash())) {
            return increaseGasIfNeed(ethSendTransaction.getTransactionHash(), rawTransaction, gasPrice, swapTransaction);
        }else {
            nonce = decrementNonce();
            log.info("Nonce decremented due to undefined tx hash. Nonce is {} now", nonce);
            throw new RuntimeException(String.format("Error send transaction (%s) : %s", rawTransaction, ethSendTransaction.getError().getMessage()));
        }
    }

    private String increaseGasIfNeed(String originalTransactionHash, RawTransaction rawTransaction, double gasPrice, boolean swapTransaction) {
        if (swapTransaction && INCREASE_GAS_MS != null && INCREASE_GAS_MS > 0) {
            List<Future<EthSendTransaction>> futures = new ArrayList<>();
            log.info("Start increase gas");
            double currentGasPrice = gasPrice;
            long endTime = System.currentTimeMillis() + INCREASE_GAS_MS;
            while (System.currentTimeMillis() <= endTime) {
                // We must increase the gas by at least 10 percent of the previous transaction
                currentGasPrice += currentGasPrice * 0.11;
                log.info(String.format("Send with increased gas:%.5f", currentGasPrice));
                RawTransaction newRawTransaction = RawTransaction.createTransaction(rawTransaction.getNonce(), formatGasPrice(currentGasPrice), rawTransaction.getGasLimit(), rawTransaction.getTo(), rawTransaction.getValue(), rawTransaction.getData());

                    Future<EthSendTransaction> future = gasIncreaserExecutor.submit(() -> {
                        try {
                            return manager.signAndSend(newRawTransaction);
                        } catch (Exception e) {
                            log.error("Error when send increase gas transaction", e);
                            return null;
                        }
                    });

                    futures.add(future);

                    sendToAdditionalNodes(newRawTransaction);

                log.info("Send increase transaction with gas {}", currentGasPrice);

                ThreadUtil.safeSleep(INCREASE_GAS_REPEAT_MS);
            }

            List<String> hashes = new ArrayList<>();
            hashes.add(originalTransactionHash);

            for (Future<EthSendTransaction> future : futures) {
                try {
                    EthSendTransaction ethSendTransaction = future.get();
                    hashes.add(ethSendTransaction.getTransactionHash());
                } catch (Exception e) {
                    // Nothing
                }
            }

            String resultHash = null;
            long maxWaitingTime = System.currentTimeMillis() + INCREASE_GAS_MAX_TRANSACTIONS_PARSE_MS;
            while (System.currentTimeMillis() < maxWaitingTime) {
                for (String hash : hashes) {
                    TransactionReceiptResponse transactionReceiptResponse = blockchainTransactionInfoService.getTransactionReceiptResponse(hash);

                    if (transactionReceiptResponse != null && transactionReceiptResponse.getTransactionReceipt() != null) {
                        resultHash = transactionReceiptResponse.getTransactionReceipt().getTransactionHash();
                        break;
                    }
                }
            }
            return resultHash;
        } else {
            return originalTransactionHash;
        }
    }

    private void sendToAdditionalNodes(RawTransaction rawTransaction) {
        for (Map.Entry<String, RawTransactionManager> additionalNodesEntry : additionalNodes.entrySet()) {
            String nodeUrl = additionalNodesEntry.getKey();
            ThreadPoolExecutor threadPoolExecutor = additionalNodesExecutors.get(nodeUrl);
            RawTransactionManager rawTransactionManager = additionalNodesEntry.getValue();

            threadPoolExecutor.execute(() -> {
                try {
                rawTransactionManager.signAndSend(rawTransaction);
                log.info("Transaction sended to additional node {}", nodeUrl);
            } catch (Exception e) {
                log.error("Exception during send transaction to additional node: {}", nodeUrl, e);
            }
            });
        }
    }

    // reduce nonce if transaction was not send
    private long decrementNonce() {
        synchronized (nonce) { // yes, even thought AtomicLong is thread-safe we synchronize with nonce validation scheduled task
            return nonce.decrementAndGet();
        }
    }

    private long getNonceAndIncrement() {
        synchronized (nonce) { // yes, even thought AtomicLong is thread-safe we synchronize with nonce validation scheduled task
            return nonce.getAndIncrement();
        }
    }

    private SwapContractAbi getSwapContractAbi() {
        return SwapContractAbi.load(CONTRACT_ADDRESS, web3j, credentials, staticGasProvider);
    }

    private BigInteger formatGasPrice(double gasPrice) {
        return BlockchainUtils.toWei(gasPrice, 9);
    }

    private boolean isBnb(String tokenId) {
        return tokenId.equalsIgnoreCase(ConfigurationConstants.BNB_ADDRESS);
    }

    private long getActualNonce() throws Exception{
        return web3j.ethGetTransactionCount(credentials.getAddress(), DefaultBlockParameterName.LATEST).send().getTransactionCount().longValue();
    }
}
