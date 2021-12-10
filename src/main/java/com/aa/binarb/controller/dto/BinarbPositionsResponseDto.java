package com.aa.binarb.controller.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Getter
@Deprecated
public class BinarbPositionsResponseDto {
    private List<SwapPositionDto> activePositions;
    private List<SwapPositionDto> closedPositions;
}
