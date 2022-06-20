//package com.aa.binarb.service.dex;
//
//import java.util.List;
//import java.util.Map;
//import java.util.Optional;
//
//import javax.annotation.PostConstruct;
//
//import com.aa.binarb.component.RestCaller;
//import com.aa.binarb.service.dex.exception.BlockchainNodesNotResponding;
//import com.aa.binarb.util.NetUtil;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.apache.commons.lang3.StringUtils;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.http.HttpMethod;
//import org.springframework.scheduling.annotation.Scheduled;
//import org.springframework.stereotype.Component;
//
//@Component
//@RequiredArgsConstructor
//@Slf4j
//public class DexNodeSelector {
//    private final static int ACTIVE_NODE_SCHEDULE_DELAY = 60 * 1000; // each minute
//    public static final String HEALTH_CHECK_REST_PATH = "health-check";
//
//    @Value("${dex.service.endpoint.primary}")
//    private String PRIMARY_SERVICE_ENDPOINT;
//
//    @Value("${dex.service.endpoint.secondary}")
//    private String SECONDARY_SERVICE_ENDPOINT;
//
//
//    private final RestCaller restCaller;
//
//    private List<String> nodesApiPool;
//    private String activeNode;
//
//    @PostConstruct
//    private void postConstruct(){
//        this.nodesApiPool = List.of(PRIMARY_SERVICE_ENDPOINT, Optional.ofNullable(SECONDARY_SERVICE_ENDPOINT).orElse(""));
//    }
//
//    @Scheduled(fixedDelay = ACTIVE_NODE_SCHEDULE_DELAY, initialDelay = ACTIVE_NODE_SCHEDULE_DELAY)
//    private void scheduled() {
//        activeNode = getActiveNode0();
//    }
//
//    public String getActiveNodeEndpoint() {
//        if (activeNode != null) {
//            return activeNode;
//        } else {
//            log.warn("Scheduled task unable to determine any alive dex service (node). Explicitly attempting to get any.");
//            String result = getActiveNode0();
//            if (result != null) {
//                log.info("Succeed to connect to node {}", result);
//                activeNode = result;
//                return result;
//            } else {
//                throw new BlockchainNodesNotResponding(nodesApiPool);
//            }
//        }
//    }
//
//    private String getActiveNode0() {
//        for (String endpoint : nodesApiPool) {
//            if (StringUtils.isNotEmpty(endpoint)) {
//                try {
//                    String response = restCaller.callForObject(NetUtil.buildUrl(endpoint, HEALTH_CHECK_REST_PATH), HttpMethod.GET, Map.of(), String.class);
//                    if (Boolean.parseBoolean(response)) {
//                        return endpoint;
//                    }
//                } catch (Exception e) {
//                    log.error("Error on health-check for {} node {}", endpoint.equals(PRIMARY_SERVICE_ENDPOINT) ? "primary" : "secondary", endpoint, e);
//                }
//            }
//        }
//        log.error("All dex services (nodes) are down!");
//        return null;
//    }
//}
