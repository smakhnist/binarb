package com.aa.binarb.service.blockchain;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.service.blockchain.abi.CoinAbi;
import com.aa.binarb.service.blockchain.abi.providers.CoinAbiProvider;
import com.aa.binarb.service.blockchain.dto.TokenInfo;
import com.aa.binarb.service.blockchain.dto.SwapResponse;
import com.aa.binarb.service.blockchain.dto.TransferResponse;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.DecimalUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.net.ntp.NtpUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import javax.annotation.PostConstruct;
import java.math.BigInteger;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class BlockchainDexService {
    private Web3j web3j;
    private Credentials credentials;
    private StaticGasProvider staticGasProvider;

    private final TokenInfoService tokenInfoService;

    private CoinAbiProvider coinAbiProvider;

    @Value("${blockchain.node.url}")
    private String NODE_URL;

    @Value("${blockchain.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    @ReloadableValue("${binarb.transactions.gas.limit}")
    private Integer GAS_LIMIT;

    @ReloadableValue("${binarb.transactions.gas.price}")
    private Integer GAS_PRICE;

    @ReloadableValue("${binarb.transactions.deadline.seconds}")
    private Integer DEADLINE_SECONDS;

    @PostConstruct
    private void postConstruct() {
        web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));

        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        // for getting price we don't need gas
        staticGasProvider = new StaticGasProvider(BigInteger.valueOf(0), BigInteger.valueOf(0));
        coinAbiProvider = new CoinAbiProvider(web3j, credentials, staticGasProvider);
    }

    public SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, String dexTokenId, List<String> path) {

        TokenInfo tokenInfoFrom = tokenInfoService.getTokenInfo(tokenFrom);
        TokenInfo tokenInfoTo = tokenInfoService.getTokenInfo(tokenTo);

        log.info("Start swap from {} to {}. minAmountOut: {}", tokenInfoFrom.getSymbol(), tokenInfoTo.getSymbol(), minAmountOut);

        System.out.println(BlockchainUtils.toWei(123456, 5).toString());

        formatGasPrice(GAS_PRICE);

        BigInteger amountInWei = BlockchainUtils.toWei(amountIn, tokenInfoFrom.getDecimals());
        BigInteger amountOutWei = BlockchainUtils.toWei(minAmountOut, tokenInfoTo.getDecimals() + 1);

        long deadline = (NtpDateProvider.getAsLong() / 1000) + DEADLINE_SECONDS;

        if (isBnb(tokenFrom)) {
            log.info("swap bnb to tokens");
        } else if (isBnb(tokenTo)) {
            log.info("swap tokens to bnb");
        }else {
            log.info("swap tokens to tokens");
        }



        return null;
    }

    private void approve(String tokenId, BigInteger amountWei, String dexTokenId) {
        CoinAbi coinAbi = coinAbiProvider.get(tokenId);

    }



    public TransferResponse transfer(String recipient, String tokenId, double amount, Integer gasLimit, Integer gasPrice) {
        return null;
    }

    private BigInteger formatGasPrice(Integer gasPrice) {
        return BlockchainUtils.toWei(gasPrice, 9);
    }

    private boolean isBnb(String tokenId) {
        return tokenId.equalsIgnoreCase(ConfigurationConstants.BNB_ADDRESS);
    }

}
