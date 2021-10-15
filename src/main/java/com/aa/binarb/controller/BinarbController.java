package com.aa.binarb.controller;

import java.lang.reflect.InvocationTargetException;
import java.util.List;

import com.aa.binarb.controller.dto.BinarbPositionsResponseDto;
import com.aa.binarb.controller.dto.HealthMonitorDto;
import com.aa.binarb.controller.dto.ReloadableValueDto;
import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.mapper.DtoMapper;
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
    private final BinarbEngine binarbEngine;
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
        HealthMonitorDto healthMonitorDto = new HealthMonitorDto();
        healthMonitorDto.setAvgDexPriceAPISynchronousCallsAmount(healthMonitorDto.getAvgDexPriceAPISynchronousCallsAmount());
        healthMonitorDto.setAvgDexPriceAPICallTime(healthMonitor.getAvgDexPriceAPICallTime().get());
        healthMonitorDto.setAvgEngineIterationTime(healthMonitor.getAvgEngineIterationTime().get());
        healthMonitorDto.setAvgPriceRefreshMillis(healthMonitor.getAvgPriceRefreshMillis().get());
        healthMonitorDto.setCurrentDexPriceAPICallTime(healthMonitor.getCurrentDexPriceAPICallTime().get());
        healthMonitorDto.setCurrentDiffPercent(healthMonitor.getCurrentDiffPercent());
        healthMonitorDto.setCurrentDexPriceAPISynchronousCallsAmount(healthMonitor.getCurrentDexPriceAPISynchronousCallsAmount().get());
        healthMonitorDto.setIlliquidInstruments(healthMonitor.getIlliquidInstruments());
        healthMonitorDto.setCurrentEngineIterationTime(healthMonitor.getCurrentEngineIterationTime().get());
        healthMonitorDto.setCurrentPriceRefreshMillis(healthMonitor.getCurrentPriceRefreshMillis().get());
        healthMonitorDto.setMaxDexPriceAPICallTime(healthMonitor.getMaxDexPriceAPICallTime().get());
        healthMonitorDto.setMaxEngineIterationTime(healthMonitor.getMaxEngineIterationTime().get());
        healthMonitorDto.setMaxPriceRefreshMillis(healthMonitor.getMaxPriceRefreshMillis().get());
        healthMonitorDto.setMaxDexPriceAPISynchronousCallsAmount(healthMonitor.getMaxDexPriceAPISynchronousCallsAmount().get());

        return healthMonitorDto;
    }

    @GetMapping("/engine/status")
    public String engineStatus() {
        return binarbEngine.isRunning() ? "Running" : "Stopped";
    }

    @GetMapping("/reset-timing-stats")
    public void resetTimingStats() {
        healthMonitor.resetTimingStatistics();
    }

    @GetMapping("/reloadable-values")
    public List<ReloadableValueDto> getReloadableValues() throws IllegalAccessException {
        return reloadablePropertiesService.getReloadableProperties();
    }

    @DeleteMapping("/delete-position/{positionId}")
    public void deletePosition(@PathVariable String positionId) {
        swapPositionService.deleteById(positionId);
    }

    @PostMapping("/engine/start")
    public String startEngine() {
        binarbEngine.start();
        return "Started";
    }

    @PostMapping("/engine/stop")
    public String stopEngine() {
        binarbEngine.stop();
        return "Stopped";
    }

    @GetMapping("/echo")
    public String echo() {
        return "echo";
    }
}
