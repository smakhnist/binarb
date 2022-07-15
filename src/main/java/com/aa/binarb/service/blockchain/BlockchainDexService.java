package com.aa.binarb.service.blockchain;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.service.blockchain.abi.DexAbi;
import com.aa.binarb.service.blockchain.abi.providers.CoinAbiProvider;
import com.aa.binarb.service.blockchain.abi.providers.DexAbiProvider;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.blockchain.dto.TokenInfo;
import com.aa.binarb.service.blockchain.dto.TransferResponse;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.ira.common.ntp.NtpDateProvider;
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
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.TransactionManager;
import org.web3j.tx.gas.StaticGasProvider;
import org.web3j.tx.response.PollingTransactionReceiptProcessor;
import org.web3j.tx.response.TransactionReceiptProcessor;

import java.math.BigInteger;
import java.util.List;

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

    private CoinAbiProvider coinAbiProvider;
    private DexAbiProvider dexAbiProvider;

    private long nonce = 0L;

    private final int CHECK_NONCE_PERIOD = 60000;

    private final Object LOCK = new Object();

    @Value("${blockchain.trading.node.url}")
    private String NODE_URL;

    @Value("${blockchain.trading.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.trading.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    @ReloadableValue("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @ReloadableValue("${binarb.transactions.gas.price}")
    private Integer GAS_PRICE;

    @ReloadableValue("${binarb.transactions.gas.price.dex}")
    private Integer DEX_GAS_PRICE;

    @ReloadableValue("${binarb.transactions.deadline.seconds}")
    private Integer DEADLINE_SECONDS;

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

        try {
            nonce = getActualNonce();
        } catch (Exception e) {
            log.error("Failed to get nonce on start", e);
        }
    }

    // if nonce was increased outside of the binarb
    @Scheduled(fixedDelay = CHECK_NONCE_PERIOD, initialDelay = CHECK_NONCE_PERIOD)
    private void updateNonce() {
        try {
            long actualNonce = getActualNonce();
            if (actualNonce > nonce) {
                synchronized (LOCK) {
                    log.info(String.format("Updated nonce from %s to %s", nonce, actualNonce));
                    nonce = actualNonce;
                }
            }
        } catch (Exception e) {
            log.error("Failed to get actual nonce", e);
        }
    }

    public SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, String dexTokenId, List<String> path, int extraGasPrice) {
        SwapResponse swapResponse = new SwapResponse();
        swapResponse.setRequestTime(NtpDateProvider.getAsDate());

        TokenInfo tokenInfoFrom = tokenInfoService.getTokenInfo(tokenFrom);
        TokenInfo tokenInfoTo = tokenInfoService.getTokenInfo(tokenTo);

        log.info("Start swap from {} to {}. amountIn: {}, minAmountOut: {}", tokenInfoFrom.getSymbol(), tokenInfoTo.getSymbol(), amountIn, minAmountOut);

        BigInteger amountInWei = BlockchainUtils.toWei(amountIn, tokenInfoFrom.getDecimals());
        BigInteger amountOutWei = BlockchainUtils.toWei(minAmountOut, tokenInfoTo.getDecimals());

        BigInteger deadline = BigInteger.valueOf((NtpDateProvider.getAsLong() / 1000) + DEADLINE_SECONDS);

        String txHash;

        DexAbi dexAbi = DexAbi.load(dexTokenId, web3j, credentials, new StaticGasProvider(formatGasPrice(DEX_GAS_PRICE), BigInteger.valueOf(GAS_LIMIT)));
        if (isBnb(tokenFrom)) {
            log.info("swap bnb to tokens");
            String data = dexAbi.swapExactETHForTokens(amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            txHash = sendTransaction(dexTokenId, data, amountInWei, DEX_GAS_PRICE + extraGasPrice);
        } else if (isBnb(tokenTo)) {
            log.info("swap tokens to bnb");
            approveIfNeed(tokenInfoFrom, amountInWei, dexTokenId);
            String data;

            if (tokenInfoFrom.isTokenTransferFee()) {
                data = dexAbi.swapExactTokensForETHSupportingFeeOnTransferTokens(amountInWei, amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            } else {
                data = dexAbi.swapExactTokensForETH(amountInWei, amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            }
            txHash = sendTransaction(dexTokenId, data, BigInteger.ZERO, DEX_GAS_PRICE + extraGasPrice);

        }else {
            approveIfNeed(tokenInfoFrom, amountInWei, dexTokenId);
            log.info("swap tokens to tokens");
            String data;

            if (tokenInfoFrom.isTokenTransferFee()) {
                data = dexAbi.swapExactTokensForTokensSupportingFeeOnTransferTokens(amountInWei, amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            }else {
                data = dexAbi.swapExactTokensForTokens(amountInWei, amountOutWei, path, credentials.getAddress(), deadline).encodeFunctionCall();
            }
            txHash = sendTransaction(dexTokenId, data, BigInteger.ZERO, DEX_GAS_PRICE + extraGasPrice);
        }

        swapResponse.setTransactionHash(txHash);
        swapResponse.setPath(path);
        swapResponse.setResponseTime(NtpDateProvider.getAsDate());
        return swapResponse;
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

    private String sendTransaction(String to, String data, BigInteger value, int gasPrice) {
        long nonce = getNonceAndIncrement();
        log.info(String.format("Send transaction with nonce %s", nonce));
        RawTransaction rawTransaction = RawTransaction.createTransaction(BigInteger.valueOf(nonce), formatGasPrice(gasPrice), staticGasProvider.getGasLimit(), to, value, data);
        EthSendTransaction ethSendTransaction;
        try {
            ethSendTransaction =  manager.signAndSend(rawTransaction);
        } catch (Exception e) {
            reduceNonce();
            throw new RuntimeException(String.format("Failed to send raw transaction %s", rawTransaction), e);
        }

        if (!ObjectUtils.isEmpty(ethSendTransaction.getTransactionHash())) {
            return ethSendTransaction.getTransactionHash();
        }else {
            reduceNonce();
            throw new RuntimeException(String.format("Error send transaction (%s) : %s", rawTransaction, ethSendTransaction.getError().getMessage()));
        }
    }

    private void reduceNonce() {
        // reduce nonce if transaction was not send
        synchronized (LOCK) {
            nonce--;
        }
    }

    private long getNonceAndIncrement() {
        long returnNonce;
        synchronized (LOCK) {
            returnNonce = nonce;
            nonce++;
        }
        return returnNonce;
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
