package com.aa.binarb.controller;

import java.util.Arrays;
import java.util.Date;
import java.util.Map;

import com.aa.binarb.controller.dto.DexServerHealthMonitorDto;
import com.aa.binarb.controller.dto.HealthMonitorDto;
import com.aa.binarb.controller.mapper.DtoMapper;
import com.aa.binarb.service.BinarbEngine;
import com.aa.binarb.service.EngineStatus;
import com.aa.binarb.service.dexserver.DexPriceServer;
import com.aa.binarb.service.dexserver.DexServerHealthMonitor;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.BuildPropertiesUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.info.BuildProperties;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static java.util.Objects.requireNonNullElse;

@RestController
@RequiredArgsConstructor
@RequestMapping("binarb/admin")
@Slf4j
public class AdminController {
    private final DtoMapper dtoMapper;
    private final HealthMonitor healthMonitor;
    private final DexServerHealthMonitor dexServerHealthMonitor;
    private final BinarbEngine binarbEngine;
    private final DexPriceServer dexPriceServer;
    private final Environment environment;
    private final Date APPLICATION_START_DATE = new Date();

    @GetMapping("/health")
    public HealthMonitorDto getHealth() {
        return dtoMapper.toDto(healthMonitor);
    }

    @GetMapping("/dex_price_health")
    public DexServerHealthMonitorDto getDexPriceHealth() {
        return dtoMapper.toDto(dexServerHealthMonitor);
    }

    @GetMapping("/engine/status")
    public EngineStatus engineStatus() {
        return binarbEngine.getStatus();
    }

    @PostMapping("/reset-timing-stats")
    public void resetTimingStats() {
        healthMonitor.resetTimingStatistics();
        dexServerHealthMonitor.resetTimingStatistics();
    }

    @PostMapping("/engine/restart")
    public String restart() {
        binarbEngine.stop();
        dexPriceServer.stop(() -> {
            dexPriceServer.start();
            binarbEngine.start();
        });
        return "Restarted";
    }

    @PostMapping("/engine/stop")
    public String stopEngine() {
        binarbEngine.stop();
        dexPriceServer.stop(() -> log.info("dexPriceServer has been stopped"));
        return "Stopped executed";
    }

    @GetMapping("/build-info")
    public Map<String, Object> getBuildInfo() {
        BuildProperties buildProperties = BuildPropertiesUtil.getBuildProperties();
        return Map.of(
                "started-date", APPLICATION_START_DATE,
                "spring.profiles.active", Arrays.toString(environment.getActiveProfiles()),
                "version", requireNonNullElse(buildProperties.getVersion(), "undefined"),
                "buildNumber", requireNonNullElse(buildProperties.get("buildNumber"), "undefined"),
                "branchName", requireNonNullElse(buildProperties.get("branchName"), "undefined")
        );
    }
}
