package com.aa.binarb.repository;

import java.util.List;

import com.aa.binarb.domain.SwapPosition;

public interface SwapPositionCustomRepository {
    List<SwapPosition> getActivePositions();

    List<SwapPosition> getClosedPositions();
}
