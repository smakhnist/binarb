package com.aa.binarb.service.blockchain;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.service.blockchain.abi.CoinAbi;
import com.aa.binarb.service.blockchain.abi.providers.CoinAbiProvider;
import com.aa.binarb.service.blockchain.dto.TokenInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.tx.gas.StaticGasProvider;

import javax.annotation.PostConstruct;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class TokenInfoService {

    private Credentials credentials;

    @Value("${blockchain.info.node.url}")
    private String NODE_URL;

    @Value("${blockchain.info.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.info.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    private final Map<String, TokenInfo> tokenInfoMap = new HashMap<>();

    private CoinAbiProvider coinAbiProvider;

    @PostConstruct
    private void postConstruct() {
        Web3j web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));

        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        // for getting price we don't need gas
        StaticGasProvider staticGasProvider = new StaticGasProvider(BigInteger.valueOf(0), BigInteger.valueOf(0));
        coinAbiProvider = new CoinAbiProvider(web3j, credentials, staticGasProvider);
    }

    public TokenInfo getTokenInfo(String tokenId) {
        if (!tokenInfoMap.containsKey(tokenId)) {
            CoinAbi coinAbi = coinAbiProvider.get(tokenId);

            TokenInfo tokenInfo = new TokenInfo();
            tokenInfo.setTokenId(tokenId);

            boolean isTransferFee = false;
            try {
                BigInteger fee = coinAbi.feeOnTransfer().send();
                isTransferFee = fee.compareTo(BigInteger.valueOf(0)) < 0;
            } catch (Exception e) {
                // it's ok. Сontract may not have this function
            }

            tokenInfo.setTokenTransferFee(isTransferFee);

            try {
                tokenInfo.setDecimals(coinAbi.decimals().send().intValue());
                tokenInfo.setSymbol(coinAbi.symbol().send());
            } catch (Exception e) {
                throw new RuntimeException(String.format("Failed to get tokenInfo for %s", tokenId), e);
            }

            // preload allowance for every dex
            Map<DexInfo, BigInteger> allowances = new HashMap<>();
            for (DexInfo dexInfo : DexInfo.values()) {
                try {
                    BigInteger allowance = coinAbi.allowance(credentials.getAddress(), dexInfo.getContractTokenId()).send();
                    allowances.put(dexInfo, allowance);
                } catch (Exception e) {
                    log.error("Failed to get allowances", e);
                }
            }

            tokenInfo.setAllowances(allowances);
            tokenInfoMap.put(tokenId, tokenInfo);
        }

        return tokenInfoMap.get(tokenId);
    }

    public void preloadCache(List<Instrument> instruments, List<String> subscribePairs) {
        log.info("Start of preloading token info...");
        // preload currency tokens
        for (String quoteCurrencyToken : ConfigurationConstants.QUOTE_CURRENCY_TOKENS.values()) {
            getTokenInfo(quoteCurrencyToken);
        }

        // preload other tokens
        for (Instrument instrument : instruments) {
            if (subscribePairs.contains(instrument.getPair())) {
                getTokenInfo(instrument.getPrimaryDexTokenId());
            }
        }

        log.info("Preload finished");
    }
}
