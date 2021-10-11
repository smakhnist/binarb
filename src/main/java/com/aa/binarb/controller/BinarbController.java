package com.aa.binarb.controller;

import java.util.List;

import com.aa.binarb.controller.dto.BinarbPositionsResponseDto;
import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.service.ui.SwapPositionsUIService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/binarb")
@Slf4j
public class BinarbController {

    private final SwapPositionsUIService swapPositionsUIService;

    @GetMapping("/positions")
    public BinarbPositionsResponseDto getPositions() {
        List<SwapPositionDto> activePositions = swapPositionsUIService.getActivePositions();
        List<SwapPositionDto> closedPositions = swapPositionsUIService.getClosedPositions();

        return new BinarbPositionsResponseDto(activePositions, closedPositions);
    }

    @GetMapping("/echo")
    public String echo() {
        return "echo";
    }

}
