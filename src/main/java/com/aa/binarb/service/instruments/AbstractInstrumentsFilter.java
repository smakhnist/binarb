package com.aa.binarb.service.instruments;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.Instrument;

public class AbstractInstrumentsFilter implements InstrumentsFilter {
    public boolean isAllowPair(String pair) {
        return ConfigurationConstants.SUPPORTED_QUOTE_CURRENCIES.stream().anyMatch(pair::endsWith);
    }
}
