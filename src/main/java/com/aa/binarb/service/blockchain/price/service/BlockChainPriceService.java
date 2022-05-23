package com.aa.binarb.service.blockchain.price.service;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.InstrumentKey;
import com.aa.binarb.exception.BlockChainCalculatePriceException;
import com.aa.binarb.exception.BlockChainPriceServiceException;
import com.aa.binarb.exception.BlockchainDataRetrievalException;
import com.aa.binarb.service.blockchain.price.service.abi.CoinAbi;
import com.aa.binarb.service.blockchain.price.service.abi.PairAbi;
import com.aa.binarb.service.blockchain.price.service.entities.BestPriceResponse;
import com.aa.binarb.service.blockchain.price.service.entities.Pair;
import com.aa.binarb.service.blockchain.price.service.entities.PriceResponse;
import com.aa.binarb.service.blockchain.price.service.entities.Reserves;
import com.aa.binarb.service.blockchain.price.service.web3j.CustomLogFilter;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import com.aa.binarb.util.ThreadUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.google.common.collect.Lists;
import io.reactivex.BackpressureStrategy;
import io.reactivex.Flowable;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.Base64Utils;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.EventValues;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.Web3jService;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.filters.LogFilter;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthBlock;
import org.web3j.protocol.core.methods.response.EthSyncing;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.websocket.WebSocketService;
import org.web3j.tx.Contract;
import org.web3j.tx.gas.StaticGasProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.utils.Async;
import org.web3j.utils.Numeric;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.math.BigInteger;
import java.net.ConnectException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;

@Service
@RequiredArgsConstructor
@Slf4j
public class BlockChainPriceService {

    private final static int MAX_LEN_ROUTE = 1;

    private final static int WEBSOCKET_RECONNECT_TIMEOUT_SECONDS = 5;

    private final static int MAX_UNSYNCED_BLOCKS = 0;

    private Credentials credentials;
    private StaticGasProvider staticGasProvider;
    private final HealthMonitor healthMonitor;
    private Web3j web3j;
    private final Map<String, Integer> decimalsMap = new ConcurrentHashMap<>();

    @Value("${blockchain.node.url}")
    private String NODE_URL;

    @Value("${blockchain.node.authorization.login}")
    private String NODE_AUTHORIZATION_LOGIN;

    @Value("${blockchain.node.authorization.password}")
    private String NODE_AUTHORIZATION_PASSWORD;

    @Value("${blockchain.node.wallet.private.key}")
    private String WALLET_PRIVATE_KEY;

    @Value("${blockchain.price.check_is_alive}")
    private boolean CHECK_IS_ALIVE;

    @Value("${blockchain.price.poll.interval}")
    private long POLL_INTERVAL;

    @Value("${blockchain.price.block.from:}")
    private Long PRICE_BLOCK_FROM;

    @Value("${blockchain.price.block.to:}")
    private Long PRICE_BLOCK_TO;

    @Value("${get.time.from.latest.block:false}")
    private boolean TIME_FROM_LATEST_BLOCK;

    @Value("${binarb.dex.price.executor.pool.size:1}")
    private int DEX_PRICE_EXECUTOR_POOL_SIZE;

    private IPriceUpdateListener priceUpdateListener;

    private FactoryAbiProvider factoryAbiProvider;
    private PairAbiProvider pairAbiProvider;

    private final Map<String, Pair> pairIdToPair = new HashMap<>();
    private final Map<String, Pair> pairTokenIdToPair = new HashMap<>();
    private final Map<InstrumentKey, List<Pair>> instrumentKeyToPairs = new HashMap<>();
    private final List<InstrumentKey> notSupportedInstruments = new ArrayList<>();

    private final List<InstrumentKey> instrumentsUpdated = new ArrayList<>();
    private ThreadPoolExecutor executorService;

    private String syncEventHash;

    private long lastUpdateTime;

    private LogFilter filter;
    private List<List<String>> generatedPathVariants;

    @PostConstruct
    private void postConstruct() {
        executorService = ThreadUtil.newFixedThreadPoolExposed(DEX_PRICE_EXECUTOR_POOL_SIZE);
        generatedPathVariants = BlockchainPriceServiceUtils.generatePaths(ConfigurationConstants.PRICE_ROUTE_COINS, MAX_LEN_ROUTE);
        web3j = Web3j.build(getWeb3jService(NODE_URL, NODE_AUTHORIZATION_LOGIN, NODE_AUTHORIZATION_PASSWORD));

        credentials = Credentials.create(WALLET_PRIVATE_KEY);
        // for getting price we don't need gas
        staticGasProvider = new StaticGasProvider(BigInteger.valueOf(0), BigInteger.valueOf(0));

        factoryAbiProvider = new FactoryAbiProvider(web3j, credentials, staticGasProvider);
        pairAbiProvider = new PairAbiProvider(web3j, credentials, staticGasProvider);

        syncEventHash = EventEncoder.encode(PairAbi.SYNC_EVENT);
    }

    public void stop() throws IOException {
        filter.cancel();
        pairIdToPair.clear();
        pairTokenIdToPair.clear();
        instrumentKeyToPairs.clear();
        notSupportedInstruments.clear();
    }

    public void start(List<Instrument> instrumentsList) {
        int count = 0;
        DefaultBlockParameter blockFrom;
        DefaultBlockParameter blockTo;

        // for prod it must be latest blocks

        if (PRICE_BLOCK_FROM != null && PRICE_BLOCK_TO != null) {
            log.warn("filter run from {} block to {}", PRICE_BLOCK_FROM, PRICE_BLOCK_TO);
            blockFrom = DefaultBlockParameter.valueOf(BigInteger.valueOf(PRICE_BLOCK_FROM));
            blockTo = DefaultBlockParameter.valueOf(BigInteger.valueOf(PRICE_BLOCK_TO));
        }else {
            blockFrom = DefaultBlockParameterName.LATEST;
            blockTo = DefaultBlockParameterName.LATEST;
        }

        List<String> addresses = new ArrayList<>();

        for (Instrument instrument : instrumentsList) {
            String factoryId = instrument.getPrimaryDexInfo().getFactoryContractTokenId();

            String quoteCurrency = instrument.getQuoteCurrency();
            String quoteCurrencyTokenId = Objects.requireNonNull(ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(quoteCurrency));
            String dexName = instrument.getPrimaryDexInfo().name();

            List<List<String>> paths = buildPaths(quoteCurrencyTokenId, instrument.getPrimaryDexTokenId());

            instrumentKeyToPairs.put(instrument.getKey(), new ArrayList<>());

            for (List<String> path : paths) {
                for (int i = 0; i < path.size() - 1; i++) {

                    String tokenFrom = path.get(i);
                    String tokenTo = path.get(i + 1);

                    String pairId1 = Pair.buildPairId(dexName, tokenFrom, tokenTo);
                    String pairId2 = Pair.buildPairId(dexName, tokenTo, tokenFrom);

                    if (!pairIdToPair.containsKey(pairId1) || !pairIdToPair.containsKey(pairId2)) {
                        try {
                            String pairTokenId = factoryAbiProvider.get(factoryId).getPair(tokenFrom, tokenTo).send();
                            // if pair exists
                            if (!pairTokenId.equalsIgnoreCase("0x0000000000000000000000000000000000000000")) {
                                PairAbi pairAbi = pairAbiProvider.get(pairTokenId);
                                // Need to know the order of coins in this pair
                                String token0 = pairAbi.token0().send();
                                String token1 = pairAbi.token1().send();

                                Pair pair = new Pair(dexName, token0, token1, new Reserves(BigInteger.valueOf(0), BigInteger.valueOf(0)), null);

                                pairIdToPair.put(pairId1, pair);
                                pairIdToPair.put(pairId2, pair);

                                pairTokenIdToPair.put(pairTokenId, pair);

                                instrumentKeyToPairs.get(instrument.getKey()).add(pair);

                                addresses.add(pairTokenId);
                            }
                        }catch (Exception e) {
                            throw new BlockChainPriceServiceException(String.format("Failed to get pair info %s", instrument.getPair()), e);
                        }
                    }else {
                        instrumentKeyToPairs.get(instrument.getKey()).add(pairIdToPair.get(pairId1));
                    }
                }
            }

            if (!isHavePairsForInstrument(instrument, dexName, paths)) {
                notSupportedInstruments.add(instrument.getKey());
            }

            count++;
            log.info("Got addresses for {} of {} instruments", count, instrumentsList.size());
        }

        EthFilter ethFilter = new EthFilter(blockFrom, blockTo, addresses).addSingleTopic(EventEncoder.encode(PairAbi.SYNC_EVENT));

        Flowable<Log> flowable = Flowable.create(
                subscriber -> {
                    filter = new CustomLogFilter(web3j, subscriber::onNext, ethFilter, this::onProcessed);
                    filter.run(Async.defaultExecutorService(), POLL_INTERVAL);
                },
                BackpressureStrategy.BUFFER);

        flowable.subscribe(this::onLog);

        log.info("Service started. Filter created with {} addresses. {} instruments marked as unsupported", addresses.size(), notSupportedInstruments.size());
    }

    private boolean isHavePairsForInstrument(Instrument instrument, String dexName, List<List<String>> paths) {
        // Checking that at least one path is available for instrument
        for (List<String> path : paths) {
            boolean pathExists =false;
            for (int i = 0; i < path.size() - 1; i++) {
                String tokenFrom = path.get(i);
                String tokenTo = path.get(i + 1);
                String pairId = Pair.buildPairId(dexName, tokenFrom, tokenTo);
                Pair pair = pairIdToPair.get(pairId);
                if (!instrumentKeyToPairs.get(instrument.getKey()).contains(pair)) {
                    pathExists = false;
                    break;
                }else {
                    pathExists = true;
                }
            }

            if (pathExists) {
                return true;
            }
        }
        return false;
    }

    private void onProcessed() {
        if (priceUpdateListener != null && (!CHECK_IS_ALIVE || isAlive())) {
            List<List<InstrumentKey>> chunks;
            synchronized (instrumentsUpdated) {
                ArrayList<InstrumentKey> listCopy = new ArrayList<>(instrumentsUpdated); // yes it's important to make copy
                int partitionSize = Math.max(listCopy.size() / (DEX_PRICE_EXECUTOR_POOL_SIZE - 1), 1);
                chunks = Lists.partition(listCopy, partitionSize);
                instrumentsUpdated.clear();
            }

            CountDownLatch countDownLatch = new CountDownLatch(chunks.size());
            StopWatch2 totalStopWatch = new StopWatch2();

            for (List<InstrumentKey> chunk : chunks) {
                executorService.submit(new Runnable() {
                    @Override
                    public void run() {
                        StopWatch2 stopWatch = new StopWatch2();
                        try {
                            chunk.forEach(instrumentKey -> priceUpdateListener.onPriceUpdate(instrumentKey));
                        } catch (Throwable e) {
                            log.error("Error onProcessed():", e);
                        } finally {
                            countDownLatch.countDown();
                            if (countDownLatch.getCount() == 0){
                                healthMonitor.getDexQuotesCallTotalTime().add(totalStopWatch.stop());
                            }
                            healthMonitor.getDexQuotesCallTime().add(stopWatch.stop());
                        }
                    }
                });
            }
            healthMonitor.getDexQuotesPoolQueueSize().add(executorService.getQueue().size());
        }
    }

    private void onLog(Log eventLog) {
        try {
            String eventHash = eventLog.getTopics().get(0);
            if (eventHash.equals(syncEventHash)) {
                Pair pair = pairTokenIdToPair.get(eventLog.getAddress());
                EventValues eventValues = Contract.staticExtractEventParameters(PairAbi.SYNC_EVENT, eventLog);
                BigInteger reserve0 = (BigInteger) eventValues.getNonIndexedValues().get(0).getValue();
                BigInteger reserve1 = (BigInteger) eventValues.getNonIndexedValues().get(1).getValue();
                onSync(pair, reserve0, reserve1, eventLog.getBlockNumber());
            }
            if (TIME_FROM_LATEST_BLOCK) {
                // for debug
                EthBlock ethBlock = web3j.ethGetBlockByHash(eventLog.getBlockHash(), false).send();
                long timestamp = ethBlock.getBlock().getTimestamp().longValue();
                lastUpdateTime = timestamp * 1000;

            }else {
                lastUpdateTime = NtpDateProvider.getAsLong();
            }
            healthMonitor.getLastDexPriceServiceUpdateTime().set(lastUpdateTime);
        } catch (Exception e) {
            log.error("Failed process log", e);
        }
    }

    private void onSync(Pair pair, BigInteger reserve0, BigInteger reserve1, BigInteger blockNumber) {
        pair.getReserves().setReserve0(reserve0);
        pair.getReserves().setReserve1(reserve1);
        pair.setUpdateBlockNumber(blockNumber);
        for (Map.Entry<InstrumentKey, List<Pair>> entry : instrumentKeyToPairs.entrySet()) {
            if (entry.getValue().contains(pair)) {
                synchronized (instrumentsUpdated) {
                    instrumentsUpdated.add(entry.getKey());
                }
            }
        }
    }


    public PriceResponse getPrice(Instrument instrument, double amount) {
        if (!notSupportedInstruments.contains(instrument.getKey())) {
            String quoteCurrency = instrument.getQuoteCurrency();
            String quoteCurrencyTokenId = Objects.requireNonNull(ConfigurationConstants.QUOTE_CURRENCY_TOKENS.get(quoteCurrency));
            BestPriceResponse bestAskPriceResponse = bestAskPrice(instrument.getPrimaryDexTokenId(), quoteCurrencyTokenId, amount, instrument.getPrimaryDexInfo());

            if (bestAskPriceResponse == null) {
                return null;
            }

            BestPriceResponse bestBidPriceResponse = bestBidPrice(instrument.getPrimaryDexTokenId(), quoteCurrencyTokenId, amount, instrument.getPrimaryDexInfo());

            if (bestBidPriceResponse == null) {
                return null;
            }

            return PriceResponse.builder()
                    .bidPrice(bestBidPriceResponse.getBestPrice())
                    .askPrice(bestAskPriceResponse.getBestPrice())
                    .amount(amount)
                    .bidPath(bestBidPriceResponse.getBestPath())
                    .askPath(bestAskPriceResponse.getBestPath())
                    .bidPairs(bestBidPriceResponse.getPairs())
                    .askPairs(bestAskPriceResponse.getPairs())
                    .dex(instrument.getPrimaryDexInfo().name())
                    .pair(instrument.getPair())
                    .time(lastUpdateTime)
                    .build();
        }else {
            return null;
        }
    }

    public void addPriceUpdateListener(IPriceUpdateListener priceUpdateListener) {
        this.priceUpdateListener = priceUpdateListener;
    }

    private BestPriceResponse bestBidPrice(String tokenId, String currencyTokenId, double amount, DexInfo dexInfo) {
        int decimalsFrom = getDecimals(currencyTokenId);
        int decimalsTo = getDecimals(tokenId);

        List<List<String>> bidPaths = buildPaths(tokenId, currencyTokenId);

        BigInteger weiAmountOut = BlockchainPriceServiceUtils.toWei(amount, decimalsFrom);

        double bestBid = Double.NEGATIVE_INFINITY;
        List<String> bestPath = null;

        for (List<String> path : bidPaths) {
            try {
                BigInteger resultWei = getAmountsIn(weiAmountOut, dexInfo, path)[0];
                double resultDouble = BlockchainPriceServiceUtils.fromWei(resultWei, decimalsTo);
                double price = 1 / (resultDouble / amount);
                if (price > bestBid) {
                    bestBid = price;
                    bestPath = path;
                }
            } catch (BlockChainCalculatePriceException e) {
                // no price. skip

            } catch (Exception e) {
                log.error("Error during get price for {} in {}", tokenId, currencyTokenId, e);
            }
        }

        if (bestPath == null) {
            return null;
        }

        return new BestPriceResponse(bestPath, bestBid, getPairsForPath(bestPath, dexInfo));
    }

    private BestPriceResponse bestAskPrice(String tokenId, String currencyTokenId, double amount, DexInfo dexInfo) {
        int decimalsFrom = getDecimals(currencyTokenId);
        int decimalsTo = getDecimals(tokenId);

        List<List<String>> askPaths = buildPaths(currencyTokenId, tokenId);

        BigInteger weiAmountIn = BlockchainPriceServiceUtils.toWei(amount, decimalsFrom);

        double bestAsk = Double.POSITIVE_INFINITY;
        List<String> bestPath = null;

        for (List<String> path : askPaths) {
            try {
                BigInteger[] resultArrayWei = getAmountsOut(weiAmountIn, dexInfo, path);
                BigInteger resultWei = resultArrayWei[resultArrayWei.length - 1];
                double resultDouble = BlockchainPriceServiceUtils.fromWei(resultWei, decimalsTo);
                double price = 1 / resultDouble * amount;
                if (price < bestAsk) {
                    bestAsk = price;
                    bestPath = path;
                }
            } catch (BlockChainCalculatePriceException e) {
                // no price. skip
            } catch (Exception e) {
                log.error("Error during get price for {} in {}", tokenId, currencyTokenId, e);
            }
        }

        if (bestPath == null) {
            return null;
        }

        return new BestPriceResponse(bestPath, bestAsk, getPairsForPath(bestPath, dexInfo));
    }

    private List<Pair> getPairsForPath(List<String> path, DexInfo dexInfo) {
        List<Pair> pairs = new ArrayList<>();
        for (int i = 0; i < path.size() - 1; i++) {
            String tokenFrom = path.get(i);
            String tokenTo = path.get(i + 1);

            String pairId = Pair.buildPairId(dexInfo.name(), tokenFrom, tokenTo);
            pairs.add(pairIdToPair.get(pairId));
        }
        return pairs;
    }


    private Web3jService getWeb3jService(String nodeUrl, String nodeLogin, String nodePass) {
        Web3jService service;

        if (nodeUrl.startsWith("ws")) {
            Map<String, String> headers = new HashMap<>();
            String authString = "Basic " + Base64Utils.encodeToString(String.format("%s:%s", nodeLogin, nodePass).getBytes());
            headers.put("Authorization", authString);

            URI uri;
            try {
                uri = new URI(nodeUrl);
            } catch (URISyntaxException e) {
                throw new IllegalArgumentException(String.format("Invalid ws address: %s", nodeUrl), e);
            }

            BlockchainWebSocketClient webSocketClient = new BlockchainWebSocketClient(uri, headers, WEBSOCKET_RECONNECT_TIMEOUT_SECONDS);
            WebSocketService webSocketService = new WebSocketService(webSocketClient, false);

            try {
                webSocketService.connect();
            }catch (ConnectException e) {
                throw new IllegalStateException(String.format("Can't connect to ws: %s", nodeUrl), e);
            }

            service = webSocketService;
        } else {
            throw new IllegalArgumentException(String.format("Invalid node address: %s", nodeUrl));
        }

        return service;
    }

    private List<List<String>> buildPaths(String tokenFrom, String tokenTo) {
        List<List<String>> result = new ArrayList<>();
        // add direct path
        result.add(Arrays.asList(tokenFrom, tokenTo));

        for (List<String> constPathVariant : generatedPathVariants) {
            // get paths without target coins and add from and to addresses
            if (!constPathVariant.contains(tokenFrom) && !constPathVariant.contains(tokenTo)) {
                List<String> path = new ArrayList<>(constPathVariant);
                path.add(0, tokenFrom);
                path.add(tokenTo);
                result.add(path);
            }
        }

        return result;
    }

    private int getDecimals(String tokenId) {
        if (!decimalsMap.containsKey(tokenId)) {
            int decimals;
            try {
                decimals = getCoinAbi(tokenId).decimals().send().intValue();
            } catch (Exception e) {
                throw new BlockchainDataRetrievalException(String.format("Can't get decimals for tokenId: %s", tokenId), e);
            }
            decimalsMap.put(tokenId, decimals);
        }
        return decimalsMap.get(tokenId);
    }

    private CoinAbi getCoinAbi(String tokenId) {
        return CoinAbi.load(tokenId, web3j, credentials, staticGasProvider);
    }


    public boolean isAlive(){
        EthSyncing ethSyncing;
        try {
            ethSyncing = this.web3j.ethSyncing().send();
        }catch (Exception e) {
            return false;
        }


        EthSyncing.Result syncResult = ethSyncing.getResult();
        if (syncResult.isSyncing()) {
            EthSyncing.Syncing syncing = (EthSyncing.Syncing) syncResult;
            long highsetBlock = Numeric.decodeQuantity(syncing.getHighestBlock()).longValue();
            long currentBlock = Numeric.decodeQuantity(syncing.getCurrentBlock()).longValue();

            long toSync = highsetBlock - currentBlock;
            return toSync <= MAX_UNSYNCED_BLOCKS;
        }else {
            return true;
        }
    }

    // functions from dex contract

    private BigInteger[] getAmountsOut(BigInteger weiAmountIn, DexInfo dexInfo, List<String> path) {
        if (path.size() < 2) {
            throw new BlockChainPriceServiceException("INVALID_PATH");
        }

        BigInteger[] amounts = new BigInteger[path.size()];
        amounts[0] = weiAmountIn;
        for (int i = 0; i < path.size() - 1; i++) {
            Reserves reserves = getReserves(dexInfo, path.get(i), path.get(i + 1));
            if (reserves == null) {
                throw new BlockChainCalculatePriceException("Pair not exists");
            }
            amounts[i + 1] = getAmountOut(amounts[i], dexInfo, reserves.getReserve0(), reserves.getReserve1());
        }
        return amounts;
    }


    private BigInteger getAmountOut(BigInteger weiAmountIn, DexInfo dexInfo, BigInteger reserveIn, BigInteger reserveOut) {
        if (weiAmountIn.compareTo(BigInteger.valueOf(0)) <= 0) {
            throw new BlockChainCalculatePriceException("INSUFFICIENT_INPUT_AMOUNT");
        }

        if (reserveIn.compareTo(BigInteger.valueOf(0)) <= 0 || reserveOut.compareTo(BigInteger.valueOf(0)) <= 0) {
            throw new BlockChainCalculatePriceException("INSUFFICIENT_LIQUIDITY");
        }

        BigInteger amountInWithFee = weiAmountIn.multiply(BigInteger.valueOf(dexInfo.getDexFeeValue()));
        BigInteger numerator = amountInWithFee.multiply(reserveOut);
        BigInteger denominator = reserveIn.multiply(BigInteger.valueOf(dexInfo.getDexFeeBase())).add(amountInWithFee);
        return numerator.divide(denominator);
    }

    private BigInteger[] getAmountsIn(BigInteger weiAmountOut, DexInfo dexInfo, List<String> path) {
        if (path.size() < 2) {
            throw new BlockChainCalculatePriceException("INVALID_PATH");
        }

        BigInteger[] amounts = new BigInteger[path.size()];
        amounts[path.size() - 1] = weiAmountOut;
        for (int i = path.size() - 1; i > 0; i--) {
            Reserves reserves = getReserves(dexInfo, path.get(i - 1), path.get(i));
            if (reserves == null) {
                throw new BlockChainCalculatePriceException("Pair not exists");
            }
            amounts[i - 1] = getAmountIn(amounts[i], dexInfo, reserves.getReserve0(), reserves.getReserve1());
        }
        return amounts;
    }


    private BigInteger getAmountIn(BigInteger weiAmountOut, DexInfo dexInfo, BigInteger reserveIn, BigInteger reserveOut) {
        if (weiAmountOut.compareTo(BigInteger.valueOf(0)) <= 0) {
            throw new BlockChainCalculatePriceException("INSUFFICIENT_OUTPUT_AMOUNT");
        }

        if (reserveIn.compareTo(BigInteger.valueOf(0)) <= 0 || reserveOut.compareTo(BigInteger.valueOf(0)) <= 0) {
            throw new BlockChainCalculatePriceException("INSUFFICIENT_LIQUIDITY");
        }

        BigInteger numerator = reserveIn.multiply(weiAmountOut).multiply(BigInteger.valueOf(dexInfo.getDexFeeBase()));
        BigInteger denominator = reserveOut.subtract(weiAmountOut).multiply(BigInteger.valueOf(dexInfo.getDexFeeValue()));
        return (numerator.divide(denominator)).add(BigInteger.valueOf(1));
    }


    private Reserves getReserves(DexInfo dexInfo, String tokenA, String tokenB) {
        String pairId = Pair.buildPairId(dexInfo.name(), tokenA, tokenB);
        Pair pair = pairIdToPair.get(pairId);
        if (pair != null) {
            Reserves reserves = pair.getReserves();
            return tokenA.equalsIgnoreCase(pair.getToken0()) ? reserves : new Reserves(reserves.getReserve1(), reserves.getReserve0());
        } else {
            return null;
        }
    }


}
