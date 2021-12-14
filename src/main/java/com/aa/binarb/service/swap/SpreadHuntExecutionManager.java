package com.aa.binarb.service.swap;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PositionStatusChangeListener;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.domain.transaction.handler.ChangePositionStatusTransactionHandler;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.audit.AuditService;
import com.aa.binarb.service.audit.AuditType;
import com.aa.binarb.service.blockchain.CoinSwapService;
import com.aa.binarb.service.databank.DatabankService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dexserver.DexPriceServerImpl;
import com.aa.binarb.service.dexserver.RequestType;
import com.aa.binarb.service.dexserver.api.Pair;
import com.aa.binarb.service.support.HealthMonitor;
import com.aa.binarb.service.swap.calculator.PnlAndSpreadCalculator;
import com.aa.binarb.service.util.InstrumentUtil;
import com.aa.binarb.spring.property.ReloadableValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@Conditional(StrategyType.SPREAD_HUNT_CONDITION.class)
public class SpreadHuntExecutionManager extends AbstractBinarbExecutionManager {

    public static final String CONSIDER_SPREAD_CLIENT_ID_PREFIX = "SpreadHuntConsiderSpreadBidSubscriptionFor";
    @ReloadableValue("${binarb.trading.max.holding.minutes}")
    private Integer MAX_HOLDING_MINUTES;

    @ReloadableValue("${binarb.entry.spread_hunt.entry.max.spread.percent}")
    private Double MAX_SPREAD_ON_ENTRY_PERCENT;

    @Value("#{${binarb.price.amounts}}") // not @ReloadableValue. Restart of engine is mandatory!
    protected Map<String, Number> AMOUNTS;

    private final Map<String, String> considerSpreadBidSubscriptions = new HashMap<>(); // tokenId -> cliendId

    public SpreadHuntExecutionManager(SwapPositionRepository swapPositionRepository,
                                      SwapTransactionRepository swapTransactionRepository,
                                      CoinSwapService coinSwapService,
                                      DexPriceServerImpl dexPriceServer,
                                      HealthMonitor healthMonitor, AuditService auditService,
                                      DatabankService databankService,
                                      PnlAndSpreadCalculator pnlAndSpreadCalculator) {
        super(pnlAndSpreadCalculator, swapPositionRepository, swapTransactionRepository, coinSwapService, dexPriceServer,
                healthMonitor, auditService, databankService);
    }

    @Override
    public boolean checkEntryPosition(PriceRecord priceRecord, Instrument instrument) {
        boolean chekEntryPosition = super.checkEntryPosition(priceRecord, instrument);
        if (MAX_SPREAD_ON_ENTRY_PERCENT != null) {
            if (chekEntryPosition) {
                final String clientId = CONSIDER_SPREAD_CLIENT_ID_PREFIX + "_" + instrument.getPair() + "_" + System.currentTimeMillis();
                Pair pair = InstrumentUtil.instrumentToPair(instrument, AMOUNTS);

                if (!considerSpreadBidSubscriptions.containsKey(instrument.getPair())) {
                    log.info("{} client initiated subscription in dexPriceServer", clientId);
                    dexPriceServer.subscribe(clientId, Collections.singletonList(pair), RequestType.BID, null);
                    considerSpreadBidSubscriptions.put(instrument.getPair(), clientId);
                }

                DexPriceResponse bidPriceResponse = dexPriceServer.bidPrice(instrument.getPair(), instrument.getPrimaryDexTokenId(), instrument.getQuoteCurrency(),
                        priceRecord.getPrimaryDexAskSize());

                priceRecord.setPrimaryDexBid(bidPriceResponse.getPrice());
                priceRecord.setPrimaryDexBidSize(priceRecord.getPrimaryDexAskSize());
                priceRecord.setRequestPrimaryDexBidTime(bidPriceResponse.getRequestTime());
                priceRecord.setPrimaryDexBidTime(bidPriceResponse.getApiResponseTime());

                double primaryDexSpreadPercent = priceRecord.calculatePrimarySpreadPercent();
                if (primaryDexSpreadPercent < MAX_SPREAD_ON_ENTRY_PERCENT){
                    log.info("Spread for {} is {}. Initiating an entry trade", instrument.getPair(), primaryDexSpreadPercent);
                    unsubscribeConsiderSpreadSubscription(instrument);
                    return true;
                } else {
                    auditService.audit(AuditType.SKIP_TRADE_BY_SPREAD,
                            String.format("Skip signal by spread. Current spread:%.2f, max spread:%.2f", primaryDexSpreadPercent, MAX_SPREAD_ON_ENTRY_PERCENT),
                            priceRecord.getInstrument());
                    return false;
                }
            } else {
                unsubscribeConsiderSpreadSubscription(instrument);
                return false;
            }

        } else {
           return chekEntryPosition;
        }
    }

    private void unsubscribeConsiderSpreadSubscription(Instrument instrument) {
        String removedClientId = considerSpreadBidSubscriptions.remove(instrument.getPair());
        if (removedClientId != null) {
            Pair pair = InstrumentUtil.instrumentToPair(instrument, AMOUNTS);
            dexPriceServer.unsubscribe(removedClientId, Collections.singletonList(pair), RequestType.BID);
            log.info("{} client has been unsubscribed", removedClientId);
        }
    }

    public boolean checkClosePosition(SwapPosition position, PriceRecord priceRecord) {
        double diffPercent = priceRecord.calculateAndGetDiffPercent();
        if (position.getPositionStatus() == PositionStatus.SWAP_PERFORMED) {
            if (diffPercent < EXIT_DIFF_PERCENT) {
                return true;
            } else {
                long positionMinutes = (System.currentTimeMillis() - position.getCreatedDate().getTime()) / 1000 / 60;
                return positionMinutes >= MAX_HOLDING_MINUTES;
            }
        } else {
            return false;
        }
    }

    public void closePosition(SwapPosition position, PriceRecord exitPriceRecord) {
        if (position.getExitTransactionId() != null) {
            throw new IllegalStateException("You're trying to close position for which exit transaction has been started");
        }

        position.setPositionStatus(PositionStatus.REVERSE_SWAP_INITIALIZED);
        position.setExitPriceRecord(exitPriceRecord);
        position.setStatusChangeListener(new SpreadHuntPositionStatusChangeListener());
        position.setExitSlippagePercent(SLIPPAGE_PERCENT);
        swapPositionRepository.save(position);

        SwapTransaction entryTransaction = swapTransactionRepository.getById(position.getEntryTransactionId());

        double exitAmountIn = entryTransaction.getActualAmountOut();
        Double bidPriceExitFloor = exitPriceRecord.getPrimaryDexBid();
        if (bidPriceExitFloor == null) {
            DexPriceResponse directBidResponse = dexPriceServer.bidPriceDirect(position.getInstrument(), position.getTokenTo(), InstrumentUtil.getCoinFromPair(position.getInstrument()), entryTransaction.getRequestedAmountIn());
            bidPriceExitFloor = directBidResponse.getPrice();
        }
        double exitMinAmountOut = calculateMinAmountOut(exitAmountIn, bidPriceExitFloor, false, SLIPPAGE_PERCENT);
        SwapTransaction exitTransaction = coinSwapService.swap(position.getId(),
                position.getTokenTo(), position.getTokenFrom(),
                position.getInstrument(), exitAmountIn, exitMinAmountOut, bidPriceExitFloor, TransactionType.EXIT,
                new ChangePositionStatusTransactionHandler(PositionStatus.REVERSE_SWAP_PERFORMED, PositionStatus.REVERSE_SWAP_ERROR));

        //better to set QuoteCurrencyUsd it in ChangePositionStatusTransactionHandler
        String instrument = exitPriceRecord.getInstrument();
        String quoteCurrency = Instrument.getQuoteCurrency(instrument);
        Double quoteCurrencyPrice = QuoteCurrencyHelper.getQuoteCurrencyPrice(databankService, quoteCurrency);
        position.setQuoteCurrencyUsd(quoteCurrencyPrice);

        position.setExitTransactionId(exitTransaction.getId());
        swapPositionRepository.save(position);
    }

    private static class SpreadHuntPositionStatusChangeListener implements PositionStatusChangeListener {
        private static final long serialVersionUID = 119431464570454330L;

        @Override
        public void onStatusChange(SwapPosition swapPosition, SwapPositionRepository swapPositionRepository) {
            if (swapPosition.getPositionStatus() == PositionStatus.REVERSE_SWAP_PERFORMED) {
                swapPosition.setPositionStatus(PositionStatus.FINISHED);
                swapPositionRepository.save(swapPosition);
            }
        }
    }
}
