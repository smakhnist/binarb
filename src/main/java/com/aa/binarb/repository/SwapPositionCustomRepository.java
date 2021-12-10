package com.aa.binarb.repository;

import java.util.List;

import com.aa.binarb.domain.SwapPosition;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SwapPositionCustomRepository {
    List<SwapPosition> getActivePositions();

    @Deprecated
    List<SwapPosition> getClosedPositions();

    Page<SwapPosition> getClosedPositions(Pageable pageable);
}
