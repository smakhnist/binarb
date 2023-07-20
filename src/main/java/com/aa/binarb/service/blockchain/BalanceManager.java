package com.aa.binarb.service.blockchain;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.binance.api.BinanceDirectApiService;
import com.aa.binarb.service.binance.dto.AccountInformationObject;
import com.aa.binarb.service.binance.dto.BinanceBalanceObject;
import com.aa.binarb.service.blockchain.abi.providers.CoinAbiProvider;
import com.aa.binarb.service.blockchain.dto.Balance;
import com.aa.binarb.spring.ApplicationContextProvider;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.response.EthGetBalance;
import org.web3j.tx.gas.StaticGasProvider;

import javax.annotation.PostConstruct;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class BalanceManager {
    private static final long BALANCES_CACHE_SECONDS = 1200;
    private static final double REQUIRED_BINANCE_BNB_BALANCE = 0.2;
    private static final double REQUIRED_WALLET_BNB_BALANCE = 0.2;
    private static final double REQUIRED_CHI_BALANCE = 100;

    private final List<Balance> balancesCache = new ArrayList<>();
    private long lastUpdatedTime;

    private final TokenInfoService tokenInfoService;
    private final BinanceDirectApiService binanceDirectApiService;
    private final Environment environment;

    private StrategyType strategyType;
    private CoinAbiProvider coinAbiProvider;
    private Credentials credentials;
    private Web3j web3j;

    @ReloadableValue("#{${binarb.trading.tradesize}}")
    protected Map<String, Number> TRADESIZE;
    @ReloadableValue("${binarb.trading.tradesize.multipler}")
    protected Double TRADESIZE_MULTIPLIER;

    @Value("${blockchain.info.node.url}")
    private String NODE_URL;

    @Value("${blockchain.info.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.info.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    @Value("${blockchain.node.contract.address}")
    private String CONTRACT_ADDRESS;

    @ReloadableValue("${blockchain.node.contract.use.chi}")
    private boolean USE_CHI;


    @PostConstruct
    private void postConstruct() {
        web3j = Web3j.build(BlockchainUtils.getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));
        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        // for getting price we don't need gas
        StaticGasProvider staticGasProvider = new StaticGasProvider(BigInteger.valueOf(0), BigInteger.valueOf(0));
        coinAbiProvider = new CoinAbiProvider(web3j, credentials, staticGasProvider);
        strategyType = StrategyType.getStrategyType(environment);
    }

    public List<Balance> getBalances() {
        if ((System.currentTimeMillis() - lastUpdatedTime) > BALANCES_CACHE_SECONDS * 1000) {
            updateBalancesCache();
        }

        return balancesCache;
    }

    private void updateBalancesCache() {
        balancesCache.clear();
        if (strategyType.equals(StrategyType.BINANCE_SHORT) || strategyType.equals(StrategyType.BINANCE_LONG)) {
            balancesCache.add(Balance.builder()
                    .balance(getBinanceBnbBalance())
                    .requiredBalance(REQUIRED_BINANCE_BNB_BALANCE)
                    .name("BINANCE BNB")
                    .build());
            // TODO

        }else {
            for (Map.Entry<String, String> coinEntry : ConfigurationConstants.QUOTE_CURRENCY_TOKENS.entrySet()) {
                String name = coinEntry.getKey();
                String tokenId = coinEntry.getValue();
                if (name.equals("BNB") && strategyType.equals(StrategyType.BINANCE_EXIT)) {
                    continue;
                }

                double tradesizeMultiplier = TRADESIZE_MULTIPLIER != null ? TRADESIZE_MULTIPLIER : 1;

                balancesCache.add(Balance.builder()
                        .balance(getTokenBalance(tokenId))
                        .requiredBalance(TRADESIZE.get(name).doubleValue() * tradesizeMultiplier)
                        .name(name)
                        .build());
            }

            if (USE_CHI) {
                balancesCache.add(Balance.builder()
                        .balance(getTokenBalance(ConfigurationConstants.CHI_ADDRESS))
                        .requiredBalance(REQUIRED_CHI_BALANCE)
                        .name("CHI")
                        .build());
            }

            balancesCache.add(Balance.builder()
                    .balance(getWalletBnbBalance())
                    .requiredBalance(REQUIRED_WALLET_BNB_BALANCE)
                    .name("WALLET BNB")
                    .build());

            if (strategyType.equals(StrategyType.BINANCE_EXIT)) {
                balancesCache.add(Balance.builder()
                        .balance(getBinanceBnbBalance())
                        .requiredBalance(REQUIRED_BINANCE_BNB_BALANCE)
                        .name("BINANCE BNB")
                        .build());
            }
        }

        lastUpdatedTime = System.currentTimeMillis();
    }

    private Double getWalletBnbBalance() {
        try {
            EthGetBalance ethGetBalance = web3j.ethGetBalance(credentials.getAddress(), DefaultBlockParameterName.LATEST).send();
            return BlockchainUtils.fromWei(ethGetBalance.getBalance(), tokenInfoService.getTokenInfo(ConfigurationConstants.BNB_ADDRESS).getDecimals());
        } catch (Exception e) {
            log.error("Eror while get wallet bnb balance", e);
            return null;
        }
    }


    private double getBinanceBnbBalance() {
        AccountInformationObject accountInformationObject = binanceDirectApiService.getAccountInfo();
        List<BinanceBalanceObject> balances = accountInformationObject.getBalances().stream().filter(binanceBalanceObject -> binanceBalanceObject.getAsset().equalsIgnoreCase("BNB")).collect(Collectors.toList());
        return balances.get(0).getFree();
    }


    private Double getTokenBalance(String tokenId) {
        try {
            BigInteger balanceWei = coinAbiProvider.get(tokenId).balanceOf(CONTRACT_ADDRESS).send();
            return BlockchainUtils.fromWei(balanceWei, tokenInfoService.getTokenInfo(tokenId).getDecimals());
        } catch (Exception e) {
            log.error("Eror while get balance of token {}", tokenId, e);
            return null;
        }
    }
}
