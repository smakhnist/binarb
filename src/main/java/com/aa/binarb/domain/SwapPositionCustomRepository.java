package com.aa.binarb.domain;

import java.util.List;

public interface SwapPositionCustomRepository {
    List<SwapPosition> getActivePositions();

    List<SwapPosition> getClosedPositions();
}
