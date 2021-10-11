package com.aa.binarb.service.pricerecord;

import java.util.Date;
import java.util.Optional;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.exception.RetrievePriceException;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dex.DEXPriceService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.swap.StrategyType;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value=StrategyType.STRATEGY_TYPE_PROPERTY, havingValue = StrategyType.DEX_ARBITRAGE)
public class DexVsDexPriceRecordSupplier implements PriceRecordSupplier {

    public PriceRecord buildPriceRecord(Instrument instrument, Long lastSignalTime) {
        // todo build primaryDex + benchmarkDex record
        throw new NotImplementedException("todo");
    }
}
