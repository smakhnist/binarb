package com.aa.binarb.service.blockchain;

import com.aa.binarb.service.blockchain.abi.CoinAbi;
import com.aa.binarb.service.dex.dto.TokenInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class TokenInfoService {

    private Web3j web3j;
    private Credentials credentials;
    private StaticGasProvider staticGasProvider;

    @Value("${blockchain.node.url}")
    private String NODE_URL;

    @Value("${blockchain.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    private final Map<String, TokenInfo> tokenInfoMap = new HashMap<>();

    @PostConstruct
    private void postConstruct() {
        web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));

        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        // for getting price we don't need gas
        staticGasProvider = new StaticGasProvider(BigInteger.valueOf(0), BigInteger.valueOf(0));
    }

    public TokenInfo getTokenInfo(String tokenId) {
        if (!tokenInfoMap.containsKey(tokenId)) {
            CoinAbi coinAbi = getCoinAbi(tokenId);
            try {
                TokenInfo tokenInfo = new TokenInfo(coinAbi.decimals().send().intValue(), coinAbi.symbol().send());
                tokenInfoMap.put(tokenId, tokenInfo);
            } catch (Exception e) {
                throw new RuntimeException(String.format("Failed to get tokenInfo for %s", tokenId), e);
            }
        }
        return tokenInfoMap.get(tokenId);
    }

    private CoinAbi getCoinAbi(String tokenId) {
        return CoinAbi.load(tokenId, web3j, credentials, staticGasProvider);
    }
}
