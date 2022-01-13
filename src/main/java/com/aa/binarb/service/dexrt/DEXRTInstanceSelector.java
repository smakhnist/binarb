package com.aa.binarb.service.dexrt;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.PostConstruct;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.dexrt.exception.DexrtClusterNotResponding;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class DEXRTInstanceSelector {
    private final static int ACTIVE_INSTANCE_SCHEDULE_DELAY = 60 * 1000; // each minute
    public static final String HEALTH_CHECK_REST_PATH = "health-check";

    @Value("${dexrt.primary.api.endpoint}")
    private String PRIMARY_DEXRT_API_ENDPOINT;

    @Value("${dexrt.secondary.api.endpoint}")
    private String SECONDARY_DEXRT_API_ENDPOINT;

    @Value("${dexrt.primary.websocket.endpoint}")
    private String PRIMARY_DEXRT_WEBSOCKET_ENDPOINT;

    @Value("${dexrt.secondary.websocket.endpoint}")
    private String SECONDARY_DEXRT_WEBSOCKET_ENDPOINT;

    private final RestCallerService restCallerService;

    private List<String> dexrtInstances;
    private String activeInstance;

    @PostConstruct
    private void postConstruct(){
        this.dexrtInstances = List.of(PRIMARY_DEXRT_API_ENDPOINT, Optional.ofNullable(SECONDARY_DEXRT_API_ENDPOINT).orElse(""));
    }

    @Scheduled(fixedDelay = ACTIVE_INSTANCE_SCHEDULE_DELAY, initialDelay = ACTIVE_INSTANCE_SCHEDULE_DELAY)
    private void scheduled() {
        activeInstance = getActiveAPIInstance0();
    }

    public String getActiveAPIInstance() {
        if (activeInstance != null) {
            return activeInstance;
        } else {
            log.warn("Scheduled task unable to determine any alive dexrt instance. Explicitly attempting to get any.");
            String result = getActiveAPIInstance0();
            if (result != null) {
                log.info("Succeed to connect to {} instance {}", primaryOrSecondary(result), result);
                activeInstance = result;
                return result;
            } else {
                throw new DexrtClusterNotResponding(dexrtInstances);
            }
        }
    }

    public String getActiveWebsocketInstance() {
        boolean isPrimary = getActiveAPIInstance().equals(PRIMARY_DEXRT_API_ENDPOINT);
        return isPrimary ? PRIMARY_DEXRT_WEBSOCKET_ENDPOINT : SECONDARY_DEXRT_WEBSOCKET_ENDPOINT;
    }

    private String getActiveAPIInstance0() {
        for (String endpoint : dexrtInstances) {
            if (StringUtils.isNotEmpty(endpoint)) {
                try {
                    String response = restCallerService.callForObject(NetUtil.buildUrl(endpoint, HEALTH_CHECK_REST_PATH), HttpMethod.GET, Map.of(), String.class);
                    if (Boolean.parseBoolean(response)) {
                        return endpoint;
                    }
                } catch (Exception e) {
                    log.error("Error on health-check for {} instance {}", primaryOrSecondary(endpoint), endpoint, e);
                }
            }
        }
        log.error("All dexrt instances are down!");
        return null;
    }

    private String primaryOrSecondary(String endpoint) {
        return endpoint.equals(PRIMARY_DEXRT_API_ENDPOINT) ? "primary" : "secondary";
    }
}
