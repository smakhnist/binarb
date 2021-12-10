package com.aa.binarb.controller;

import java.lang.reflect.InvocationTargetException;
import java.util.List;

import com.aa.binarb.controller.dto.BinarbPositionsResponseDto;
import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.mapper.DtoMapper;
import com.aa.binarb.repository.SwapPositionCustomRepository;
import com.aa.binarb.service.swap.SwapPositionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/binarb")
@Slf4j
public class BinarbController {
    private final DtoMapper dtoMapper;
    private final SwapPositionCustomRepository swapPositionCustomRepository;
    private final SwapPositionService swapPositionService;

    @GetMapping("/positions")
    @Deprecated
    public BinarbPositionsResponseDto getPositions() throws InvocationTargetException, IllegalAccessException {
        List<SwapPositionDto> activePositions = dtoMapper.toDtoList(swapPositionCustomRepository.getActivePositions());
        List<SwapPositionDto> closedPositions = dtoMapper.toDtoList(swapPositionCustomRepository.getClosedPositions());

        return new BinarbPositionsResponseDto(activePositions, closedPositions);
    }

    @GetMapping("/active-positions")
    public List<SwapPositionDto> getActivePositions() throws InvocationTargetException, IllegalAccessException {
        return dtoMapper.toDtoList(swapPositionCustomRepository.getActivePositions());
    }

    @GetMapping("/closed-positions")
    public Page<SwapPositionDto> getActivePositions(@RequestParam int page, @RequestParam int size) throws InvocationTargetException, IllegalAccessException {
        return dtoMapper.toDtoPage(swapPositionCustomRepository.getClosedPositions(PageRequest.of(page, size)));
    }

    @DeleteMapping("/delete-position/{positionId}")
    public void deletePosition(@PathVariable String positionId) {
        swapPositionService.deleteById(positionId);
    }

    @PostMapping("/close-position/{positionId}")
    public void closePosition(@PathVariable String positionId) {
        swapPositionService.closeById(positionId);
    }

    @GetMapping("/echo")
    public String echo() {
        return "echo";
    }
}
