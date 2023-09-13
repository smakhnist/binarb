package com.aa.binarb.domain;


import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.spring.ApplicationContextProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.annotation.Id;

import javax.validation.constraints.NotNull;
import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Slf4j
public class SwapPosition {
    @Id
    private String id;

    @NotNull
    private Date createdDate;

    @NotNull
    private PositionStatus positionStatus;

    private BinanceExchangeStatus binanceExchangeStatus;

    private String entryTransactionId;
    private String exitTransactionId;

    // for Binance exit manager
    private String binanceDepositTransactionId;
    private String binanceWithdrawTransactionId;
    private String depositContractTransactionId;

    private double totalEntryFeeUsd = 0.0;
    private double totalExitFeeUsd = 0.0;

    @NotNull
    private String instrumentId;
    @NotNull
    private String instrument;
    private Double size;
    private Double setupMultiplier;
    private String tokenFrom;
    private String tokenTo;

    @NotNull
    private PriceRecord entryPriceRecord;
    private List<String> entryDexes;
    private PriceRecord exitPriceRecord;

    private Double entryDiffPercent;
    private Double entryDiffBetweenStraigtAndMultidex;
    private Double entryInOutSpreadPercent;
    private Double minDesiredProfitPercent;
    private Double entrySlippagePercent;
    private Double entryProjectedGrossPnlUsd;
    private Double exitSlippagePercent;

    private Double quoteCurrencyUsd;
    private Double pnl;
    private Double pnlUsd;
    private StrategyType strategyType;
    private Exchange benchmarkExchange;
    private boolean isManuallyClosed;

    private PositionStatusChangeListener statusChangeListener;

    public void setStatusChangeListener(PositionStatusChangeListener statusChangeListener) {
        if (statusChangeListener != null){
            this.statusChangeListener = statusChangeListener;
        } else {
            throw new UnsupportedOperationException("You're trying define multiple statusChangeListeners per SwapPosition which isn't permitted!");
        }
    }

    public void setPositionStatus(PositionStatus positionStatus) {
        this.positionStatus = positionStatus;
        callStatusChangeListener();
    }
    public void setBinanceExchangeStatus(BinanceExchangeStatus binanceExchangeStatus) {
        this.binanceExchangeStatus = binanceExchangeStatus;
        callStatusChangeListener();
    }

    private synchronized void callStatusChangeListener() {
        if (statusChangeListener != null) {
            try {
                statusChangeListener.onStatusChange(this, ApplicationContextProvider.get().getBean(SwapPositionRepository.class));
            } catch (Exception e) {
                log.error("Error in PositionStatusChangeListener.onStatusChange:", e);
                throw e;
            }
        }
    }
}
