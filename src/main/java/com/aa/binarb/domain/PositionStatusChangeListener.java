package com.aa.binarb.domain;

import com.aa.binarb.repository.SwapPositionRepository;

import java.io.Serializable;

public interface PositionStatusChangeListener extends Serializable {
    void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository);
}

