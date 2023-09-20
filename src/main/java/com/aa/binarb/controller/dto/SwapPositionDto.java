package com.aa.binarb.controller.dto;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.Exchange;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.PriceRecord;
import com.aa.binarb.service.StrategyType;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import lombok.Getter;
import lombok.Setter;

import java.util.Date;
import java.util.List;

@Getter
@Setter // setters are used with reflections
public class SwapPositionDto {
    private String id;

    private Date createdDate;

    private PositionStatus positionStatus;
    private BinanceExchangeStatus binanceExchangeStatus;

    private SwapTransactionDto entryTransaction;
    private SwapTransactionDto exitTransaction;
    private SwapTransactionDto binanceDepositTransaction;
    private SwapTransactionDto binanceWithdrawTransaction;
    private SwapTransactionDto depositContractTransaction;

    private double totalEntryFeeUsd;
    private double totalExitFeeUsd;

    private String instrument;
    private Double size;
    private Double setupMultiplier;
    private String tokenFrom;
    private String tokenTo;

    private DexInfo dexInfo;

    private Double entryDiffPercent;
    private Double entryDiffBetweenStraigtAndMultidex;
    private Double entryInOutSpreadPercent;
    private Double minDesiredProfitPercent;

    private Double entrySlippagePercent;
    private Double entryProjectedGrossPnlUsd;
    private Integer entryExtraGasPrice;

    private Double exitSlippagePercent;

    private PriceRecord entryPriceRecord;
    private List<String> entryDexes;
    private PriceRecord exitPriceRecord;

    private Double quoteCurrencyUsd;
    private Double pnl;
    private Double pnlUsd;
    private Exchange benchmarkExchange;
    private StrategyType strategyType;

}
