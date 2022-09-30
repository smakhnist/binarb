package com.aa.binarb.service.pricerecord;

import com.aa.binarb.domain.DexPriceRecord;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.blockchain.BlockchainSwapService;
import com.aa.binarb.service.dexrt.DexRTMultidexService;
import com.aa.binarb.service.dexrt.DexRTService;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.AbstractBinarbExecutionManager;
import com.aa.binarb.service.swap.CheckEntryPositionResponse;
import com.aa.binarb.service.swap.QuoteCurrencyHelper;
import com.aa.binarb.util.ThreadUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Conditional;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.ThreadPoolExecutor;


@Service
@Conditional(StrategyType.PRICE_RECORDER_CONDITION.class)
@Slf4j
public class PriceRecorderManager extends AbstractBinarbExecutionManager {

    private static final String COLLECTION_NAME_FORMAT = "RECORDS_%s_%s";
    private static final DateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd");
    private final MongoTemplate mongoTemplate;
    private final ThreadPoolExecutor executor = ThreadUtil.newSingleThreadExecutorExposed();

    public PriceRecorderManager(SwapPositionRepository swapPositionRepository, SwapTransactionRepository swapTransactionRepository, BlockchainSwapService blockchainSwapService, QuoteCurrencyHelper quoteCurrencyHelper,
                                HealthMonitor healthMonitor, DexRTMultidexService dexRTMultidexService, AuditService auditService, DexRTService dexRTService, MongoTemplate mongoTemplate) {
        super(swapPositionRepository, swapTransactionRepository, blockchainSwapService, quoteCurrencyHelper, healthMonitor, dexRTMultidexService, auditService, dexRTService);
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public CheckEntryPositionResponse checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        if (priceRecord.getIsPrimaryUpdate()) {
            DexPriceRecord dexPriceRecord = new DexPriceRecord();
            dexPriceRecord.setBidLevels(priceRecord.getPrimaryDexOfferRT().getBidLevels());
            dexPriceRecord.setAskLevels(priceRecord.getPrimaryDexOfferRT().getAskLevels());
            dexPriceRecord.setTime(new Date(priceRecord.getPrimaryDexOfferRT().getDepartureTime()));
            dexPriceRecord.setLatestChangeBlockNumber(priceRecord.getPrimaryDexOfferRT().getLatestChangeBlockNumber());

            executor.execute(() -> mongoTemplate.save(dexPriceRecord, collectionName(instrument.getPair(), dexPriceRecord.getTime())));
        }
        return CheckEntryPositionResponse.noEntry(0);
    }

    @Override
    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        return false;
    }

    @Override
    public SwapPosition openPosition(Instrument instrument, PriceRecord entryPriceRecord, CheckEntryPositionResponse checkEntryPositionResponse) {
        return null;
    }

    @Override
    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord, Instrument instrument) {

    }

    private String collectionName(String pair, Date date) {
        return String.format(COLLECTION_NAME_FORMAT, DATE_FORMAT.format(date), pair);
    }

}
