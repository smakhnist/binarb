package com.aa.binarb.controller;

import com.aa.binarb.controller.dto.SwapPositionDto;
import com.aa.binarb.controller.mapper.DtoMapper;
import com.aa.binarb.service.blockchain.BalanceManager;
import com.aa.binarb.service.blockchain.dto.Balance;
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

import java.lang.reflect.InvocationTargetException;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/binarb")
@Slf4j
public class BinarbController {
    private final DtoMapper dtoMapper;
    private final SwapPositionService swapPositionService;
    private final BalanceManager balanceManager;

    @GetMapping("/active-positions")
    public List<SwapPositionDto> getActivePositions() throws InvocationTargetException, IllegalAccessException {
        return dtoMapper.toDtoList(swapPositionService.getActivePositions());
    }

    @GetMapping("/entry-error-positions")
    public Page<SwapPositionDto> getEntryErrorPositions(@RequestParam int page, @RequestParam int size) throws InvocationTargetException, IllegalAccessException {
        return dtoMapper.toDtoPage(swapPositionService.getEntryErrorPositions(PageRequest.of(page, size)));
    }

    @GetMapping("/closed-positions")
    public Page<SwapPositionDto> getClosedPositions(@RequestParam int page, @RequestParam int size) throws InvocationTargetException, IllegalAccessException {
        return dtoMapper.toDtoPage(swapPositionService.getClosedPositions(PageRequest.of(page, size)));
    }

    @DeleteMapping("/delete-position/{positionId}")
    public void deletePosition(@PathVariable String positionId) {
        swapPositionService.deleteById(positionId);
    }

    @PostMapping("/close-position/{positionId}")
    public void closePosition(@PathVariable String positionId) {
        swapPositionService.closeById(positionId);
    }

    @GetMapping("/balances")
    public List<Balance> balances() {
        return balanceManager.getBalances();
    }

    @GetMapping("/echo")
    public String echo() {
        return "echo from binarb";
    }
}
