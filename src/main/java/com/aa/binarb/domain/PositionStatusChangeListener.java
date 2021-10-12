package com.aa.binarb.domain;

import java.io.Serializable;

import com.aa.binarb.repository.SwapPositionRepository;

public interface PositionStatusChangeListener extends Serializable {
    void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository);
}

