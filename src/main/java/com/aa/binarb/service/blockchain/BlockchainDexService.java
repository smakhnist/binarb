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
import com.aa.binarb.service.blockchain.abi.providers.CoinAbiProvider;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.blockchain.dto.TokenInfo;
import com.aa.binarb.service.blockchain.dto.TransferResponse;
import com.aa.binarb.util.ThreadUtil;
import com.aa.dexrt.api.DexPathItem;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpMethod;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.ObjectUtils;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.RawTransaction;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.gas.StaticGasProvider;

;

@Service
@RequiredArgsConstructor
@Slf4j
public class BlockchainDexService {
    private Web3j web3j;
    private Credentials credentials;
    private StaticGasProvider staticGasProvider;
    private RawTransactionManager manager;

    private final TokenInfoService tokenInfoService;
    private final RestCaller restCaller;

    private final Map<String, RawTransactionManager> additionalNodes = new HashMap<>();
    private final Map<String, ThreadPoolExecutor> additionalNodesExecutors = new HashMap<>();
    private final ExecutorService transactionsExecutor = Executors.newSingleThreadExecutor();

    private CoinAbiProvider coinAbiProvider;
    private final AtomicLong nonce = new AtomicLong();

    private final int CHECK_NONCE_PERIOD = 60000;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Value("${blockchain.trading.node.url}")
    private String NODE_URL;

    @Value("#{${blockchain.additional.swap.nodes:{}}}")
    private List<Map<String, String>> ADDITIONAL_NODES_URL;

    @Value("${blockchain.trading.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.trading.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    @Value("${blockchain.node.contract.address}")
    private String CONTRACT_ADDRESS;

    @ReloadableValue("${blockchain.node.contract.use.chi}")
    private boolean USE_CHI;

    @ReloadableValue("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @ReloadableValue("${binarb.transactions.gas.price}")
    private Integer GAS_PRICE;

    @ReloadableValue("${binarb.transactions.deadline.seconds}")
    private Integer DEADLINE_SECONDS;

    @Value("${dexrt.dex.commissions.endpoint}")
    private String DEXRT_COMMISSIONS_ENDPOINT;

    // after reloadable values inited
    @EventListener
    public void handleContextRefresh(ContextRefreshedEvent event) {
        log.info("Init Blockchain dex service");
        web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));
        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        manager = new RawTransactionManager(web3j, credentials, 56);
        staticGasProvider = new StaticGasProvider(formatGasPrice(GAS_PRICE), BigInteger.valueOf(GAS_LIMIT));
        coinAbiProvider = new CoinAbiProvider(web3j, credentials, staticGasProvider);

        for (Map<String, String> additionalNode : ADDITIONAL_NODES_URL) {
            String nodeUrl = additionalNode.get("url");
            String login = additionalNode.get("login");
            String password = additionalNode.get("password");
            Web3j web3j = Web3j.build(BlockchainUtils.getWeb3jService(nodeUrl, login, password));
            additionalNodes.put(nodeUrl, new RawTransactionManager(web3j, credentials, 56));
            additionalNodesExecutors.put(nodeUrl, ThreadUtil.newSingleThreadExecutorExposed());
        }

        Map<String, Map<String, Double>> commissonsMap = restCaller.callForObject(DEXRT_COMMISSIONS_ENDPOINT, HttpMethod.GET, Map.of(), Map.class);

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
//        List<String> pairs = new ArrayList<>();
//        List<BigInteger> fees = new ArrayList<>();
//        List<BigInteger> baseFees = new ArrayList<>();
//        List<String> tokensPath = new ArrayList<>();
//
//        tokensPath.add(path.get(0).getTokensPath().get(0));
//
//        String tokenFrom = path.get(0).getTokenFrom();
//        String tokenTo = path.get(path.size() - 1).getTokenTo();
//
//        for (DexPathItem dexPathItem : path) {
//
//            for (int i = 0; i < dexPathItem.getTokensPath().size() - 1; i++) {
//                String pairId = BlockchainUtils.pairFor(dexPathItem.getTokensPath().get(i), dexPathItem.getTokensPath().get(i + 1), dexPathItem.getDexPair().getDex());
//                pairs.add(pairId);
//                tokensPath.add(dexPathItem.getTokensPath().get(i + 1));
//                DexCommissions dexCommissions = pairIdToCommissions.get(pairId);
//                fees.add(BigInteger.valueOf(dexCommissions.getDexFeeValue()));
//                baseFees.add(BigInteger.valueOf(dexCommissions.getDexFeeBase()));
//            }
//        }
//        return callSwap(tokenFrom, tokenTo, amountIn, minAmountOut, gasPrice, tokensPath, pairs, fees, baseFees);
        return null;
    }

    @Deprecated
    public SwapResponse swapSingleDex(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, DexInfo dexInfo, List<String> path, int gasPrice) {
//        List<String> pairs = new ArrayList<>();
//        List<BigInteger> fees = new ArrayList<>();
//        List<BigInteger> baseFees = new ArrayList<>();
//
//        for (int i = 0; i < path.size() - 1; i++) {
//            String pairId = BlockchainUtils.pairFor(path.get(i), path.get(i + 1), dexInfo);
//            pairs.add(pairId);
//            DexCommissions dexCommissions = pairIdToCommissions.get(pairId);
//            fees.add(BigInteger.valueOf(dexCommissions.getDexFeeValue()));
//            baseFees.add(BigInteger.valueOf(dexCommissions.getDexFeeBase()));
//        }
//        return callSwap(tokenFrom, tokenTo, amountIn, minAmountOut, gasPrice, path, pairs, fees, baseFees);
        return null;
    }

    public SwapResponse swapDirectV3(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, DexInfo dexInfo, List<String> path, int gasPrice) {
//        List<String> pairs = new ArrayList<>();
//        List<BigInteger> fees = new ArrayList<>();
//        List<BigInteger> baseFees = new ArrayList<>();
//
//        for (int i = 0; i < path.size() - 1; i++) {
//            String pairId = BlockchainUtils.pairFor(path.get(i), path.get(i + 1), dexInfo);
//            pairs.add(pairId);
//            DexCommissions dexCommissions = pairIdToCommissions.get(pairId);
//            fees.add(BigInteger.valueOf(dexCommissions.getDexFeeValue()));
//            baseFees.add(BigInteger.valueOf(dexCommissions.getDexFeeBase()));
//        }
//        return callSwap(tokenFrom, tokenTo, amountIn, minAmountOut, gasPrice, path, pairs, fees, baseFees);
        return null;
    }

    private SwapResponse callSwap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, double gasPrice,
                                  List<String> path, List<String> pairs, List<BigInteger> fees, List<BigInteger> baseFees) {
//        SwapResponse swapResponse = new SwapResponse();
//        swapResponse.setRequestTime(NtpDateProvider.getAsDate());
//
//        TokenInfo tokenInfoFrom = tokenInfoService.getTokenInfo(tokenFrom);
//        TokenInfo tokenInfoTo = tokenInfoService.getTokenInfo(tokenTo);
//
//        log.info("Start swap from {} to {}. amountIn: {}, minAmountOut: {}, path: {}", tokenInfoFrom.getSymbol(), tokenInfoTo.getSymbol(), amountIn, minAmountOut, path);
//
//        BigInteger amountInWei = BlockchainUtils.toWei(amountIn, tokenInfoFrom.getDecimals());
//        BigInteger amountOutWei = BlockchainUtils.toWei(minAmountOut, tokenInfoTo.getDecimals());
//
//        SwapContractAbi swapContractAbi = getSwapContractAbi();
//
//        String txHash;
//        String data;
//
//        if (USE_CHI) {
//            if (tokenInfoFrom.isTokenTransferFee()) {
//                data = swapContractAbi.sTFCH(amountInWei, amountOutWei, path, pairs, fees, baseFees).encodeFunctionCall();;
//            } else {
//                data = swapContractAbi.sCH(amountInWei, amountOutWei, path, pairs, fees, baseFees).encodeFunctionCall();;
//            }
//        } else {
//            if (tokenInfoFrom.isTokenTransferFee()) {
//                data = swapContractAbi.sTF(amountInWei, amountOutWei, path, pairs, fees, baseFees).encodeFunctionCall();;
//            } else {
//                data = swapContractAbi.s(amountInWei, amountOutWei, path, pairs, fees, baseFees).encodeFunctionCall();;
//            }
//        }
//
//        txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, gasPrice, true);
//
//        swapResponse.setTransactionHash(txHash);
//        swapResponse.setPath(path);
//        swapResponse.setResponseTime(NtpDateProvider.getAsDate());
//        return swapResponse;
        return null;
    }

    public TransferResponse transfer(String recipient, String tokenId, double amount) {
//        TokenInfo tokenInfo = tokenInfoService.getTokenInfo(tokenId);
//        BigInteger amountWei = BlockchainUtils.toWei(amount, tokenInfo.getDecimals());
//
//        String txHash;
//
//        if (isBnb(tokenId)) {
//            txHash = sendTransaction(recipient, "", amountWei, GAS_PRICE, false);
//        } else {
//            String data = coinAbiProvider.get(tokenId).transfer(recipient, amountWei).encodeFunctionCall();
//            txHash = sendTransaction(tokenId, data, BigInteger.ZERO, GAS_PRICE, false);
//        }
//
//        return new TransferResponse(txHash);

        return null;
    }

    public TransferResponse transferByContract(String recipient, String tokenId, double amount) {
//        TokenInfo tokenInfo = tokenInfoService.getTokenInfo(tokenId);
//        BigInteger amountWei = BlockchainUtils.toWei(amount, tokenInfo.getDecimals());
//
//        SwapContractAbi swapContractAbi = getSwapContractAbi();
//        String data = swapContractAbi.transfer(tokenId, recipient, amountWei).encodeFunctionCall();
//        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE, false);
//
//        return new TransferResponse(txHash);

        return null;
    }

    private String sendTransaction(String to, String data, BigInteger value, double gasPrice, boolean sendToAdditionalNodes) {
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

        if (sendToAdditionalNodes) {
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
            return ethSendTransaction.getTransactionHash();
        }else {
            nonce = decrementNonce();
            log.info("Nonce decremented due to undefined tx hash. Nonce is {} now", nonce);
            throw new RuntimeException(String.format("Error send transaction (%s) : %s", rawTransaction, ethSendTransaction.getError().getMessage()));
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

//    private SwapContractAbi getSwapContractAbi() {
//        return SwapContractAbi.load(CONTRACT_ADDRESS, web3j, credentials, staticGasProvider);
//    }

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
