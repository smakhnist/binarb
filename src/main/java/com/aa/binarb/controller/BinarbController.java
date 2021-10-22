package com.aa.binarb.controller;

import java.lang.reflect.InvocationTargetException;
import java.util.List;

import com.aa.binarb.controller.dto.BinarbPositionsResponseDto;
import com.aa.binarb.controller.dto.DexServerHealthMonitorDto;
import com.aa.binarb.controller.dto.HealthMonitorDto;
import com.aa.binarb.controller.dto.ReloadableValueDto;
import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.mapper.DtoMapper;
import com.aa.binarb.service.EngineStatus;
import com.aa.binarb.service.dexserver.DexPriceServerImpl;
import com.aa.binarb.service.dexserver.DexServerHealthMonitor;
import com.aa.binarb.service.swap.SwapPositionService;
import com.aa.binarb.spring.property.ReloadablePropertiesService;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.service.BinarbEngine;
import com.aa.binarb.service.support.HealthMonitor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/binarb")
@Slf4j
public class BinarbController {
    private final DtoMapper dtoMapper;
    private final SwapPositionCustomRepository swapPositionCustomRepository;
    private final HealthMonitor healthMonitor;
    private final DexServerHealthMonitor dexServerHealthMonitor;
    private final BinarbEngine binarbEngine;
    private final DexPriceServerImpl dexPriceServer;
    private final ReloadablePropertiesService reloadablePropertiesService;
    private final SwapPositionService swapPositionService;

    @GetMapping("/positions")
    public BinarbPositionsResponseDto getPositions() throws InvocationTargetException, IllegalAccessException {
        List<SwapPositionDto> activePositions = dtoMapper.toDtoList(swapPositionCustomRepository.getActivePositions());
        List<SwapPositionDto> closedPositions = dtoMapper.toDtoList(swapPositionCustomRepository.getClosedPositions());

        return new BinarbPositionsResponseDto(activePositions, closedPositions);
    }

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

    @GetMapping("/reset-timing-stats")
    public void resetTimingStats() {
        healthMonitor.resetTimingStatistics();
        dexServerHealthMonitor.resetTimingStatistics();
    }

    @GetMapping("/reloadable-values")
    public List<ReloadableValueDto> getReloadableValues() throws IllegalAccessException {
        return reloadablePropertiesService.getReloadableProperties();
    }

    @DeleteMapping("/delete-position/{positionId}")
    public void deletePosition(@PathVariable String positionId) {
        swapPositionService.deleteById(positionId);
    }

    @PostMapping("/close-position/{positionId}")
    public void closePosition(@PathVariable String positionId) {
        swapPositionService.closeById(positionId);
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

    @GetMapping("/echo")
    public String echo() {
        return "echo";
    }
}
