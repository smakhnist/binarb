package com.aa.binarb.service.dexserver;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dexserver.api.Pair;
import com.aa.binarb.service.dexserver.api.SubscribeRequest;
import com.aa.binarb.service.dexserver.api.SubscribedCallback;
import com.aa.binarb.service.dexserver.api.UnsubscribeRequest;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;


@Component
@Slf4j
@RequiredArgsConstructor
public class DexPriceServerImpl implements DexPriceServerClient, DexPriceServer {
    private final DexServerHealthMonitor healthMonitor;

    private final DexPriceService dexPriceService;

    private final Map<Element, Set<String>> pairToClientIds = new ConcurrentHashMap<>(); // pair -> clientIds

    private final Map<Element, DexPriceResponse> cache = new ConcurrentHashMap<>(); // pair -> to response

    private final Map<String, List<UnsubscribeRequest>> unsubscribeRequests = new HashMap<>(); // clientId -> List of pairs list
    private final Map<String, List<SubscribeRequest>> subscribeRequests = new HashMap<>(); // clientId -> SubscribeRequest

    private ExecutorService threadPoolExecutor;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    @ReloadableValue("${dex.price.server.thread.pool.size}")
    private Integer THREAD_POOL_SIZE;

    private Runnable onStopCallback;

    public void start() {
        DexPriceServerStatus status = getStatus();
        if (status != DexPriceServerStatus.STOPPED) {
            throw new UnsupportedOperationException(String.format("Engine isn't stopped. Status: '%s'", status));
        } else {
            isRunning.set(true);
        }

        dexPriceService.init();

        new Thread(() -> {
            while (isRunning.get()) {
                iterate();
            }

            if (!isRunning.get()) { // always true actually
                pairToClientIds.clear();
                cache.clear();
                unsubscribeRequests.clear();
                subscribeRequests.clear();
                healthMonitor.resetTimingStatistics();

                if (onStopCallback != null) {
                    onStopCallback.run();
                }
            }
        }).start();
    }

    public void stop() {
        stop(null);
    }

    public void stop(Runnable onStop) {
        if (isRunning.get()) {
            onStopCallback = onStop;
            isRunning.set(false);
        } else {
            if (onStop != null) {
                onStop.run();
            }
        }
    }

    public DexPriceResponse bidPrice(String name, String tokenId, String currency, double amount) {
        return getPrice(name, tokenId, currency, amount, false);
    }

    public DexPriceResponse askPrice(String name, String tokenId, String currency, double amount) {
        return getPrice(name, tokenId, currency, amount, true);
    }

    public DexPriceResponse getPrice(String name, String tokenId, String currency, double amount, boolean isAsk) {
        Pair pair = new Pair(name, tokenId, currency, amount);
        Element element = getElementsByType(pair, isAsk ? RequestType.ASK : RequestType.BID).get(0);
        DexPriceResponse cacheResponse = cache.get(element);
        if (cacheResponse == null) { // may be client having a pending subscription, but at same moment he already wants to request prices
            // todo kafka log it if there is no clientId or pending subscription request!
            log.info("Responding {} price for {} not from cache", isAsk ? "ask" : "bid", name);
            DexPriceResponse dexPriceResponse = dexPriceService.getPrice(tokenId, currency, amount, isAsk);
            // do not put in  cache! Too dangerous.
            return dexPriceResponse;
        } else {
            return cacheResponse;
        }
    }

    public DexPriceResponse askPriceDirect(String name, String tokenId, String currency, double amount) {
        return dexPriceService.getPriceBypassLimiter(tokenId, currency, amount, true);
    }

    public DexPriceResponse bidPriceDirect(String name, String tokenId, String currency, double amount) {
        return dexPriceService.getPriceBypassLimiter(tokenId, currency, amount, false);
    }

    public void subscribe(String clientId, List<Pair> pairs, RequestType requestType, SubscribedCallback callback) {
        subscribeRequests.putIfAbsent(clientId, new ArrayList<>());
        subscribeRequests.get(clientId).add(new SubscribeRequest(pairs, requestType, callback));
    }

    public void unsubscribe(String clientId, List<Pair> pairs, RequestType requestType) {
        unsubscribeRequests.putIfAbsent(clientId, new ArrayList<>());
        List<UnsubscribeRequest> unsubscribeRequests = this.unsubscribeRequests.get(clientId);
        synchronized (unsubscribeRequests) {
            unsubscribeRequests.add(new UnsubscribeRequest(pairs, requestType));
        }
    }

    public void unsubscribeAll(String clientId) {
        List<Pair> toUnsubscribe = new ArrayList<>();
        for (Map.Entry<Element, Set<String>> entry : pairToClientIds.entrySet()) {
            Element element = entry.getKey();
            Set<String> clientIds = entry.getValue();
            if (clientIds.contains(clientId)) {
                toUnsubscribe.add(element.pair);
            }
        }
        unsubscribe(clientId, toUnsubscribe, RequestType.BID_ASK);
    }

    public boolean isSubscribed(String clientId, Pair pair, boolean isAsk) {
        Element element = new Element(pair, isAsk);
        boolean isSubscribed = pairToClientIds.getOrDefault(element, Collections.emptySet()).contains(clientId);
        if (!isSubscribed) {
            List<SubscribeRequest> clientSubscribeRequests = subscribeRequests.getOrDefault(clientId, Collections.emptyList());
            for (SubscribeRequest clientRequest : clientSubscribeRequests) {
                boolean matchType = clientRequest.getRequestType() == RequestType.BID_ASK ||
                        (isAsk) ? clientRequest.getRequestType() == RequestType.ASK : clientRequest.getRequestType() == RequestType.BID;
                if (matchType && clientRequest.getPairs().contains(pair)) {
                    return true;
                }
            }
            return false;
        } else {
            return true;
        }
    }

    public DexPriceServerStatus getStatus() {
        if (isRunning.get()) {
            return DexPriceServerStatus.RUNNING;
        } else {
            if (threadPoolExecutor != null && !threadPoolExecutor.isTerminated()) {
                return DexPriceServerStatus.STOP_PENDING;
            } else {
                return DexPriceServerStatus.STOPPED;
            }
        }
    }

    private void iterate() {
        StopWatch2 stopWatch = new StopWatch2();

        performUnsubscriptionRequests();
        performSubscriptionRegistration();

        threadPoolExecutor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        CountDownLatch latch = new CountDownLatch(pairToClientIds.size());

        for (Map.Entry<Element, Set<String>> entry : pairToClientIds.entrySet()) {
            threadPoolExecutor.execute(() -> {
                try {
                    Element element = entry.getKey();
                    cache.put(element, dexPriceService.getPrice(element.getTokenId(), element.getCurrency(),
                            element.getAmount(), element.isAsk()));
                } catch (Exception e) {
                    log.error("Exception during get dex price: {}", e.getMessage(), e);
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            if (!latch.await(100, TimeUnit.SECONDS)) { // 100 sec
                log.error("Engine iteration takes too long to be performed (>100 seconds)!");
            }
        } catch (InterruptedException e) {
            log.error("Engine iteration interrupted for some reason", e);
        } finally {
            threadPoolExecutor.shutdown();
        }

        if (isRunning.get()) {
            performSubscriptionCallbacks();
        }

        long iterationMillis = stopWatch.stop();
        healthMonitor.getCurrentDexServerIterationTime().set(iterationMillis);
        healthMonitor.getMaxDexServerIterationTime().getAndAccumulate(iterationMillis, Math::max);
        healthMonitor.getAvgDexServerIterationTime().addAngGet(iterationMillis);
    }

    private void performUnsubscriptionRequests() {
        for (Map.Entry<String, List<UnsubscribeRequest>> entry : unsubscribeRequests.entrySet()) {
            String clientId = entry.getKey();
            List<UnsubscribeRequest> clientRequests = entry.getValue();
            synchronized (clientRequests) { // yes synchronized is mandatory, adding to list is performed in other threads
                for (Iterator<UnsubscribeRequest> it = clientRequests.iterator(); it.hasNext(); ) {
                    UnsubscribeRequest request = it.next();
                    for (Pair pair : request.getPairs()) {
                        for (Element element : getElementsByType(pair, request.getRequestType())) {
                            Set<String> currentClientIds = pairToClientIds.get(element);
                            if (currentClientIds != null) {
                                currentClientIds.remove(clientId);

                                if (currentClientIds.isEmpty()) { // remove element if it does not have any clients subscribed
                                    pairToClientIds.remove(element);
                                    cache.remove(element);
                                }
                            }
                        }
                    }
                    it.remove(); // remove handled request
                }
            }
        }
    }

    private List<Element> getElementsByType(Pair pair, RequestType requestType) {
        switch (requestType) {
            case ASK:
                return Collections.singletonList(new Element(pair, true));
            case BID:
                return Collections.singletonList(new Element(pair, false));
            case BID_ASK:
                return Arrays.asList(new Element(pair, true), new Element(pair, false));
            default:
                throw new IllegalArgumentException(String.format("Unexpected requestType %s", requestType));
        }
    }

    private void performSubscriptionRegistration() {
        for (Map.Entry<String, List<SubscribeRequest>> entry : subscribeRequests.entrySet()) {
            String clientId = entry.getKey();
            List<SubscribeRequest> clientRequests = entry.getValue();

            for (SubscribeRequest request : clientRequests) {
                for (Pair pair : request.getPairs()) {
                    for (Element element : getElementsByType(pair, request.getRequestType())) {
                        pairToClientIds.putIfAbsent(element, new HashSet<>());
                        Set<String> currentClients = pairToClientIds.get(element);
                        currentClients.add(clientId);
                        request.setRegistered(true);
                    }
                }
            }
        }
    }

    private void performSubscriptionCallbacks() {
        for (Map.Entry<String, List<SubscribeRequest>> entry : subscribeRequests.entrySet()) {
            List<SubscribeRequest> clientRequests = entry.getValue();

            for (Iterator<SubscribeRequest> it = clientRequests.iterator(); it.hasNext(); ) {
                SubscribeRequest request = it.next();
                if (request.isRegistered()) {
                    List<Pair> subscribedResponseList = new ArrayList<>();
                    for (Pair pair : request.getPairs()) {
                        List<Element> elements = getElementsByType(pair, request.getRequestType());
                        boolean contains = elements.stream().allMatch(cache::containsKey);
                        if (contains) {
                            subscribedResponseList.add(pair);
                        }
                    }
                    if (request.getCallback() != null) {
                        request.getCallback().onSubscribed(subscribedResponseList);
                    }
                    it.remove(); // remove request
                }
            }
        }
    }

    @AllArgsConstructor
    @EqualsAndHashCode(exclude = {"name", "pair"})
    @Getter
    private static class Element {
        private final String tokenId;
        private final String currency;
        private final boolean isAsk;
        private final double amount;
        private final String name;
        private final Pair pair;

        public Element(Pair pair, boolean isAsk) {
            this.tokenId = pair.getTokenId();
            this.currency = pair.getCurrency();
            this.amount = pair.getAmount();
            this.isAsk = isAsk;

            this.name = pair.getName();
            this.pair = pair;
        }
    }
}
