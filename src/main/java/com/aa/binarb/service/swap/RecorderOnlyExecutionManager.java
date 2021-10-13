package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.dex.DEXPriceService;
import com.aa.binarb.service.support.HealthMonitor;
import org.apache.commons.lang3.NotImplementedException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Conditional(StrategyType.RECORDER_ONLY_CONDITION.class)
public class RecorderOnlyExecutionManager implements BinarbExecutionManager {

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord) {
        return false;
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return false;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord) {
        return null;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord) {

    }
}
