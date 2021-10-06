package com.aa.binarb.controller.dto;

import com.aa.binarb.domain.SwapPosition;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Getter
public class BinarbPositionsResponseDto {
    private List<SwapPosition> activePositions;
    private List<SwapPosition> closedPositions;
}
