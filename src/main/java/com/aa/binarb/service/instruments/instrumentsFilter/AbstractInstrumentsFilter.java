package com.aa.binarb.service.instruments.instrumentsFilter;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.service.instruments.instrumentsFilter.InstrumentsFilter;

public class AbstractInstrumentsFilter implements InstrumentsFilter {
    public boolean isAllowPair(String pair) {
        return ConfigurationConstants.SUPPORTED_QUOTE_CURRENCIES.stream().anyMatch(pair::endsWith);
    }
}
