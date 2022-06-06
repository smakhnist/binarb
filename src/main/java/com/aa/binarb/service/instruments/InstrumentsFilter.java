package com.aa.binarb.service.instruments;

import com.aa.binarb.domain.Instrument;

public interface InstrumentsFilter {
    boolean isAllowInstrument(Instrument instrument);
}
