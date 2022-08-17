package com.aa.binarb.service.blockchain;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.DexCommissions;
import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.service.blockchain.abi.SwapContractAbi;
import com.aa.binarb.service.blockchain.abi.providers.CoinAbiProvider;
import com.aa.binarb.service.blockchain.abi.providers.DexAbiProvider;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.blockchain.dto.TokenInfo;
import com.aa.binarb.service.blockchain.dto.TransferResponse;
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
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;
import org.web3j.tx.response.TransactionReceiptProcessor;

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

    private CoinAbiProvider coinAbiProvider;
    private DexAbiProvider dexAbiProvider;
    private Map<String, DexCommissions> pairIdToCommissions;

    private final AtomicLong nonce = new AtomicLong();

    private final int CHECK_NONCE_PERIOD = 60000;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Value("${blockchain.trading.node.url}")
    private String NODE_URL;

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
        dexAbiProvider = new DexAbiProvider(web3j, credentials, staticGasProvider);

        Map<String, Map<String, Double>> commissonsMap = restCaller.callForObject(DEXRT_COMMISSIONS_ENDPOINT, HttpMethod.GET, Map.of(), Map.class);
        pairIdToCommissions = OBJECT_MAPPER.convertValue(commissonsMap, new TypeReference<>() {});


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

    public SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, String dexTokenId, List<String> path, int gasPrice) {
        SwapResponse swapResponse = new SwapResponse();
        swapResponse.setRequestTime(NtpDateProvider.getAsDate());

        TokenInfo tokenInfoFrom = tokenInfoService.getTokenInfo(tokenFrom);
        TokenInfo tokenInfoTo = tokenInfoService.getTokenInfo(tokenTo);

        log.info("Start swap from {} to {}. amountIn: {}, minAmountOut: {}", tokenInfoFrom.getSymbol(), tokenInfoTo.getSymbol(), amountIn, minAmountOut);

        BigInteger amountInWei = BlockchainUtils.toWei(amountIn, tokenInfoFrom.getDecimals());
        BigInteger amountOutWei = BlockchainUtils.toWei(minAmountOut, tokenInfoTo.getDecimals());

        BigInteger deadline = BigInteger.valueOf((NtpDateProvider.getAsLong() / 1000) + DEADLINE_SECONDS);

        String txHash;

        if (isBnb(tokenFrom)) {
            log.info("swap bnb to tokens");
            String data = dexAbiProvider.get(dexTokenId).swapExactETHForTokens(amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            txHash = sendTransaction(dexTokenId, data, amountInWei, gasPrice);
        } else if (isBnb(tokenTo)) {
            log.info("swap tokens to bnb");
            approveIfNeed(tokenInfoFrom, amountInWei, dexTokenId);
            String data;

            if (tokenInfoFrom.isTokenTransferFee()) {
                data = dexAbiProvider.get(dexTokenId).swapExactTokensForETHSupportingFeeOnTransferTokens(amountInWei, amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            } else {
                data = dexAbiProvider.get(dexTokenId).swapExactTokensForETH(amountInWei, amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            }
            txHash = sendTransaction(dexTokenId, data, BigInteger.ZERO, gasPrice);

        }else {
            approveIfNeed(tokenInfoFrom, amountInWei, dexTokenId);
            log.info("swap tokens to tokens");
            String data;

            if (tokenInfoFrom.isTokenTransferFee()) {
                data = dexAbiProvider.get(dexTokenId).swapExactTokensForTokensSupportingFeeOnTransferTokens(amountInWei, amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            }else {
                data = dexAbiProvider.get(dexTokenId).swapExactTokensForTokens(amountInWei, amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            }
            txHash = sendTransaction(dexTokenId, data, BigInteger.ZERO, gasPrice);
        }

        swapResponse.setTransactionHash(txHash);
        swapResponse.setPath(path);
        swapResponse.setResponseTime(NtpDateProvider.getAsDate());
        return swapResponse;
    }

    public SwapResponse swapByContract(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, DexInfo dexInfo, List<String> path, int gasPrice) {
        SwapResponse swapResponse = new SwapResponse();
        swapResponse.setRequestTime(NtpDateProvider.getAsDate());

        TokenInfo tokenInfoFrom = tokenInfoService.getTokenInfo(tokenFrom);
        TokenInfo tokenInfoTo = tokenInfoService.getTokenInfo(tokenTo);

        log.info("Start swap from {} to {}. amountIn: {}, minAmountOut: {}", tokenInfoFrom.getSymbol(), tokenInfoTo.getSymbol(), amountIn, minAmountOut);

        BigInteger amountInWei = BlockchainUtils.toWei(amountIn, tokenInfoFrom.getDecimals());
        BigInteger amountOutWei = BlockchainUtils.toWei(minAmountOut, tokenInfoTo.getDecimals());

        SwapContractAbi swapContractAbi = getSwapContractAbi();

        List<String> pairs = new ArrayList<>();
        List<BigInteger> fees = new ArrayList<>();
        List<BigInteger> baseFees = new ArrayList<>();

        for (int i = 0; i < path.size() - 1; i++) {
            String pairId = BlockchainUtils.pairFor(path.get(i), path.get(i + 1), dexInfo);
            pairs.add(pairId);
            DexCommissions dexCommissions = pairIdToCommissions.get(pairId);
            fees.add(BigInteger.valueOf(dexCommissions.getDexFeeValue()));
            baseFees.add(BigInteger.valueOf(dexCommissions.getDexFeeBase()));
        }

        String txHash;
        String data;

        if (USE_CHI) {
            if (tokenInfoFrom.isTokenTransferFee()) {
                data = swapContractAbi.swapWithTokenFeeUsingChi(amountInWei, amountOutWei, path, pairs, fees, baseFees).encodeFunctionCall();;
            } else {
                data = swapContractAbi.swapUsingChi(amountInWei, amountOutWei, path, pairs, fees, baseFees).encodeFunctionCall();;
            }
        } else {
            if (tokenInfoFrom.isTokenTransferFee()) {
                data = swapContractAbi.swapWithTokenFee(amountInWei, amountOutWei, path, pairs, fees, baseFees).encodeFunctionCall();;
            } else {
                data = swapContractAbi.swap(amountInWei, amountOutWei, path, pairs, fees, baseFees).encodeFunctionCall();;
            }
        }

        txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, gasPrice);

        swapResponse.setTransactionHash(txHash);
        swapResponse.setPath(path);
        swapResponse.setResponseTime(NtpDateProvider.getAsDate());
        return swapResponse;
    }

    public SwapResponse swapCycleByContract() {
        // todo for swap entry+exit cycle contract (dex_arbitrage)
        return null;
    }

    private void approveIfNeed(TokenInfo tokenInfo, BigInteger amountWei, String dexTokenId) {
        DexInfo dexInfo = DexInfo.fromContractTokenId(dexTokenId);

        if (tokenInfo.getAllowances().get(dexInfo).compareTo(amountWei) <= 0) {
            log.info("Approve {} for dex {}", tokenInfo.getSymbol(), dexInfo.name());
            try {
                BigInteger approveValue = amountWei.multiply(BigInteger.valueOf(1000)); // x 1000 values

                String data = coinAbiProvider.get(tokenInfo.getTokenId()).approve(dexTokenId,  approveValue).encodeFunctionCall();

                String txHash = sendTransaction(tokenInfo.getTokenId(), data, BigInteger.ZERO, GAS_PRICE);

                // wait for complete
                TransactionReceiptProcessor receiptProcessor = new PollingTransactionReceiptProcessor(
                        web3j,
                        TransactionManager.DEFAULT_POLLING_FREQUENCY,
                        TransactionManager.DEFAULT_POLLING_ATTEMPTS_PER_TX_HASH);

                TransactionReceipt receipt = receiptProcessor.waitForTransactionReceipt(txHash);

                if (receipt.getStatus().equalsIgnoreCase("0x1")) {
                    log.info("Approve {} completed for dex {}", tokenInfo.getSymbol(), dexInfo.name());
                    tokenInfo.getAllowances().put(dexInfo, tokenInfo.getAllowances().get(dexInfo).add(approveValue));

                } else {
                    throw new RuntimeException(String.format("Approve failed (%s)", txHash));
                }
            } catch (Exception e) {
                throw new RuntimeException("Exception during approve", e);
            }

        }
    }


    public TransferResponse transfer(String recipient, String tokenId, double amount) {
        TokenInfo tokenInfo = tokenInfoService.getTokenInfo(tokenId);
        BigInteger amountWei = BlockchainUtils.toWei(amount, tokenInfo.getDecimals());

        String txHash;

        if (isBnb(tokenId)) {
            txHash = sendTransaction(recipient, "", amountWei, GAS_PRICE);
        } else {
            String data = coinAbiProvider.get(tokenId).transfer(recipient, amountWei).encodeFunctionCall();
            txHash = sendTransaction(tokenId, data, BigInteger.ZERO, GAS_PRICE);
        }

        return new TransferResponse(txHash);
    }

    public TransferResponse transferByContract(String recipient, String tokenId, double amount) {
        TokenInfo tokenInfo = tokenInfoService.getTokenInfo(tokenId);
        BigInteger amountWei = BlockchainUtils.toWei(amount, tokenInfo.getDecimals());

        SwapContractAbi swapContractAbi = getSwapContractAbi();
        String data = swapContractAbi.transfer(tokenId, recipient, amountWei).encodeFunctionCall();
        String txHash = sendTransaction(CONTRACT_ADDRESS, data, BigInteger.ZERO, GAS_PRICE);

        return new TransferResponse(txHash);
    }

    private String sendTransaction(String to, String data, BigInteger value, int gasPrice) {
        long nonce = getNonceAndIncrement();
        log.info("Send transaction with nonce {}", nonce);
        RawTransaction rawTransaction = RawTransaction.createTransaction(BigInteger.valueOf(nonce), formatGasPrice(gasPrice), staticGasProvider.getGasLimit(), to, value, data);
        EthSendTransaction ethSendTransaction;
        try {
            ethSendTransaction =  manager.signAndSend(rawTransaction);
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

    private BigInteger formatGasPrice(Integer gasPrice) {
        return BlockchainUtils.toWei(gasPrice, 9);
    }

    private boolean isBnb(String tokenId) {
        return tokenId.equalsIgnoreCase(ConfigurationConstants.BNB_ADDRESS);
    }

    private long getActualNonce() throws Exception{
        return web3j.ethGetTransactionCount(credentials.getAddress(), DefaultBlockParameterName.LATEST).send().getTransactionCount().longValue();
    }
}
