package com.aa.binarb.service.instruments;

import com.aa.binarb.configuration.ConfigurationConstants;
import com.aa.binarb.domain.Instrument;
import org.springframework.stereotype.Service;

@Service
public abstract class AbstractInstrumentsFilter implements InstrumentsFilter{
    public boolean isAllowInstrument(Instrument instrument) {
        return ConfigurationConstants.SUPPORTED_QUOTE_CURRENCIES.stream().anyMatch(quoteCurrency -> instrument.getPair().endsWith(quoteCurrency));
    }
}
