package com.aa.binarb.service.instruments;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.Instrument;

public class AbstractInstrumentsFilter implements InstrumentsFilter {
    public boolean isAllowInstrument(Instrument instrument) {
        return ConfigurationConstants.SUPPORTED_QUOTE_CURRENCIES.stream().anyMatch(quoteCurrency -> instrument.getPair().endsWith(quoteCurrency));
    }
}
