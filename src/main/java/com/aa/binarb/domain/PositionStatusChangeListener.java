package com.aa.binarb.domain;

import java.io.Serializable;
import java.util.function.BiConsumer;

public interface PositionStatusChangeListener extends BiConsumer<SwapPosition, PositionStatus>, Serializable {
}
