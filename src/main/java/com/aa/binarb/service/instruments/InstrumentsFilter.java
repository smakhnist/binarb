package com.aa.binarb.service.instruments;

import com.aa.binarb.domain.Instrument;

public interface InstrumentsFilter {
    boolean isAllowPair(String pair);
}
