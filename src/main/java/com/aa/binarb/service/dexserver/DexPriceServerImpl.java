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
import com.aa.binarb.service.dexserver.callback.SubscribedCallback;
import com.aa.binarb.spring.property.ReloadableValue;
import com.aa.binarb.util.StopWatch2;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class DexPriceServerImpl {
    private final DexServerHealthMonitor healthMonitor;

    private final Map<Element, Set<String>> pairToClientIds = new ConcurrentHashMap<>(); // pair -> clientIds

    private final Map<Element, DexPriceResponse> cache = new ConcurrentHashMap<>(); // pair -> to response

    private final Map<String, List<UnsubscribeRequest>> unsubscribeRequests = new HashMap<>(); // clientId -> List of pairs list
    private final Map<String, List<SubscribeRequest>> subscribeRequests = new HashMap<>(); // clientId -> SubscribeRequest

    private ExecutorService threadPoolExecutor;
    private final AtomicBoolean isRunning = new AtomicBoolean();

    @ReloadableValue("${dex.price.server.thread.pool.size}")
    private Integer THREAD_POOL_SIZE;

    public void start() {
        DexPriceServerStatus status = getStatus();
        if (status != DexPriceServerStatus.STOPPED) {
            throw new UnsupportedOperationException(String.format("Engine isn't stopped. Status: '%s'", status));
        } else {
            isRunning.set(true);
        }
        new Thread(() -> {
            while (isRunning.get()) {
                iterate();
            }
        }).start();
    }

    public void stop() {
        isRunning.set(false);
    }

    public DexPriceResponse bidPrice(String tokenId, String currency, double amount) {
        // todo kaniztra
//        String cacheId = getCacheId(tokenId, currency, false);
//        return getPrice(tokenId, currency, amount, BID_SERVICE_ENDPOINT, cacheId);
        return null;
    }

    public DexPriceResponse askPrice(String tokenId, String currency, double amount) {
        // todo kaniztra
//        String cacheId = getCacheId(tokenId, currency, true);
//        return getPrice(tokenId, currency, amount, ASK_SERVICE_ENDPOINT, cacheId);
        return null;
    }

    public void subscribe(String clientId, List<String> pairs, RequestType requestType, SubscribedCallback callback) {
        subscribeRequests.putIfAbsent(clientId, new ArrayList<>());
        subscribeRequests.get(clientId).add(new SubscribeRequest(pairs, requestType, callback));
    }

    public void unsubscribe(String clientId, List<String> pairs, RequestType requestType) {
        unsubscribeRequests.putIfAbsent(clientId, new ArrayList<>());
        unsubscribeRequests.get(clientId).add(new UnsubscribeRequest(pairs, requestType));
    }

    public void unsubscribeAll(String clientId) {
        // todo
    }

    public DexPriceServerStatus getStatus() {
        if (isRunning.get()){
            return DexPriceServerStatus.RUNNING;
        } else {
            if (threadPoolExecutor != null && !threadPoolExecutor.isTerminated()){
                return DexPriceServerStatus.STOP_PENDING;
            } else {
                return DexPriceServerStatus.STOPPED;
            }
        }
    }

    private void iterate() {
        log.info("Iteration started");
        StopWatch2 stopWatch = new StopWatch2();

        performUnsubscriptionRequests();
        performSubscriptionRegistration();

        threadPoolExecutor = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        CountDownLatch latch = new CountDownLatch(pairToClientIds.size());
        for (Map.Entry<Element, Set<String>> entry : pairToClientIds.entrySet()) {
            Element element = entry.getKey();
            // todo kaniztra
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

        performSubscriptionCallbacks();

        long iterationMillis = stopWatch.stop();
        healthMonitor.getCurrentDexServerIterationTime().set(iterationMillis);
        healthMonitor.getMaxDexServerIterationTime().getAndAccumulate(iterationMillis, Math::max);
        healthMonitor.getAvgDexServerIterationTime().addAngGet(iterationMillis);

        log.info("Iteration finished in {}", iterationMillis);
    }

    private void performUnsubscriptionRequests() {
        for (Map.Entry<String, List<UnsubscribeRequest>> entry : unsubscribeRequests.entrySet()) {
            String clientId = entry.getKey();
            List<UnsubscribeRequest> clientRequests = entry.getValue();
            for (Iterator<UnsubscribeRequest> it = clientRequests.iterator(); it.hasNext(); ) {
                UnsubscribeRequest request = it.next();
                for (String pair : request.pairs) {
                    for (Element element : getElementsByType(pair, request.requestType)){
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

    private List<Element> getElementsByType(String pair, RequestType requestType) {
        switch (requestType){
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
                for (String pair : request.pairs) {
                    for (Element element : getElementsByType(pair, request.requestType)) {
                        pairToClientIds.putIfAbsent(element, new HashSet<>());
                        Set<String> currentClients = pairToClientIds.get(element);
                        currentClients.add(clientId);
                        request.registered = true;
                    }
                }
            }
        }
    }

    private void performSubscriptionCallbacks() {
        for (Map.Entry<String, List<SubscribeRequest>> entry : subscribeRequests.entrySet()) {
            String clientId = entry.getKey();
            List<SubscribeRequest> clientRequests = entry.getValue();

            for (Iterator<SubscribeRequest> it = clientRequests.iterator(); it.hasNext(); ) {
                SubscribeRequest request = it.next();
                if (request.registered) {
                    Set<String> subscribedResponseList = new HashSet<>();
                    for (String pair : request.pairs){
                        List<Element> elements = getElementsByType(pair, request.requestType);
                        boolean contains = elements.stream().allMatch(element -> cache.containsKey(element));
                        if (contains){
                            subscribedResponseList.add(pair);
                        }
                    }
                    request.callback.onSubscribed(subscribedResponseList);
                    it.remove(); // remove request
                }
            }
        }
    }

    @AllArgsConstructor
    private static class UnsubscribeRequest {
        private final List<String> pairs;
        private final RequestType requestType;
    }

    private static class SubscribeRequest {
        private final List<String> pairs;
        private final RequestType requestType;
        private final SubscribedCallback callback;
        private boolean registered;

        public SubscribeRequest(List<String> pairs, RequestType requestType, SubscribedCallback callback) {
            this.pairs = pairs;
            this.requestType = requestType;
            this.callback = callback;
        }
    }

    @AllArgsConstructor
    @EqualsAndHashCode
    private static class Element {
        private final String pair;
        private final boolean isAsk;
    }
}
