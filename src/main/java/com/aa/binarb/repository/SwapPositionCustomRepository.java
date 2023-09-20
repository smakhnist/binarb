package com.aa.binarb.repository;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface SwapPositionCustomRepository {
    List<SwapPosition> getActivePositions();

    Page<SwapPosition> getClosedPositions(Pageable pageable);

    Page<SwapPosition> getEntryErrorPositions(Pageable pageable);

    void updatePositionStatus(SwapPosition swapPosition, PositionStatus positionStatus);

    void updateBinanceExchangeStatus(SwapPosition swapPosition, BinanceExchangeStatus binanceExchangeStatus);
}
