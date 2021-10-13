package com.aa.binarb.controller;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.aa.binarb.controller.dto.BinarbPositionsResponseDto;
import com.aa.binarb.controller.dto.ReloadableValueDto;
import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.mapper.DtoMapper;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.service.BinarbEngine;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.spring.property.PropertyRepository;
import com.aa.binarb.spring.property.ReloadablePropertiesListener;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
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
    private final PropertyRepository propertyRepository;
    private final HealthMonitor healthMonitor;
    private final BinarbEngine binarbEngine;
    @Autowired
    private ReloadablePropertiesListener reloadablePropertiesListener;

    @GetMapping("/positions")
    public BinarbPositionsResponseDto getPositions() throws InvocationTargetException, IllegalAccessException {
        List<SwapPositionDto> activePositions = dtoMapper.toDtoList(swapPositionCustomRepository.getActivePositions());
        List<SwapPositionDto> closedPositions = dtoMapper.toDtoList(swapPositionCustomRepository.getClosedPositions());

        return new BinarbPositionsResponseDto(activePositions, closedPositions);
    }

    @GetMapping("/health")
    public HealthMonitor getHealth() {
        return healthMonitor;
    }

    @GetMapping("/engine/status")
    public String engineStatus() {
        return binarbEngine.getIsRunning().get() ? "Running" : "Stopped";
    }

    @GetMapping("/reloadable-values")
    public List<ReloadableValueDto> getReloadableValues() throws IllegalAccessException {
        List<ReloadableValueDto> result = new ArrayList<>();
        for (Map.Entry<Object, List<ReloadablePropertiesListener.ReloadableValueInfo>> entry : reloadablePropertiesListener.getBeanToReloadableValuesMap().entrySet()) {
            Object bean = entry.getKey();
            List<ReloadablePropertiesListener.ReloadableValueInfo> reloadableValueInfos = entry.getValue();
            for (ReloadablePropertiesListener.ReloadableValueInfo reloadableValueInfo : reloadableValueInfos) {
                Field field = reloadableValueInfo.getField();
                field.setAccessible(true);
                Object value = field.get(bean);
                String propertyKeyName = reloadableValueInfo.getPropertyKeyName();
                boolean isMongo = propertyRepository.findOneByKey(propertyKeyName).isPresent();
                result.add(new ReloadableValueDto(propertyKeyName, value, isMongo, bean.getClass().getName()));
            }
        }
        return result;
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
