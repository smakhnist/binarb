package com.aa.binarb.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.util.ObjectUtils;

@Data
public class Instrument {
    @Id
    private String id;

    private String pair;

    private String primaryDexTokenId;

    private double binanceExchangeStepSize;
    private double binancePriceTickSize;

    // for binance_exit
    private String binanceBaseCoinTokenId;
    private String binanceQuoteCoinTokenId; // quote currency {BTC, ETH, USDT, BUSD, BNB} token Id

    private DexInfo primaryDexInfo;

    private boolean corePair;

    @JsonIgnore
    @Transient
    private String quoteCurrency;

    public String getQuoteCurrency() {
        if (ObjectUtils.isEmpty(quoteCurrency)) {
            quoteCurrency = InstrumentUtil.getQuoteCurrency(pair);
        }
        return quoteCurrency;
    }

    @JsonIgnore
    public String getExchangeTokenId() {
        return primaryDexInfo.getContractTokenId();
    }

    @JsonIgnore
    public InstrumentKey getKey(){
        return new InstrumentKey(pair, primaryDexInfo);
    }

    @JsonIgnore
    public String getBaseCurrency() {
        return InstrumentUtil.getBaseCurrency(pair, getQuoteCurrency());
    }
}
