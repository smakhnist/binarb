package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.dexserver.api.SubscribedCallback;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = StrategyType.STRATEGY_TYPE_PROPERTY, havingValue = StrategyType.DEX_ARBITRAGE)
public class DexArbitragePriceRecordSupplier implements PriceRecordSupplier {

    public PriceRecord buildPriceRecord(Instrument instrument, Long lastSignalTime) {
        // todo build primaryDex + benchmarkDex record
        throw new NotImplementedException("todo");
    }

    @Override
    public void onStart(List<Instrument> instruments) {
        throw new NotImplementedException("todo");
    }

    @Override
    public void onStop() {
        throw new NotImplementedException("todo");
    }

    @Override
    public void onEntrySignal(PriceRecord priceRecord, Instrument instrument) {
        throw new NotImplementedException("todo");
    }

    @Override
    public void subscribeInstruments(List<Instrument> instruments) {
        throw new NotImplementedException("todo");
    }

    @Override
    public void unsubscribeInstruments(List<Instrument> instruments) {
        throw new NotImplementedException("todo");
    }

    @Override
    public boolean isReady(Instrument instrument, boolean isAsk) {
        return false;
    }

}
