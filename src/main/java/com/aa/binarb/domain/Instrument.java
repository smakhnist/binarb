package com.aa.binarb.domain;

import com.aa.binarb.configuration.ConfigurationConstants;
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

    // for 'dex_arbitrage' only!
    private String benchmarkDexTokenId;
    private DexInfo benchmarkDexInfo;

    @JsonIgnore
    @Transient
    private String quoteCurrency;

    public String getQuoteCurrency() {
        if (ObjectUtils.isEmpty(quoteCurrency)) {
            quoteCurrency = getQuoteCurrency(pair);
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

    public static String getQuoteCurrency(String pair){
        for (String quoteCurrency : ConfigurationConstants.SUPPORTED_QUOTE_CURRENCIES) {
            if (pair.endsWith(quoteCurrency)) {
                return quoteCurrency;
            }
        }
        throw new IllegalArgumentException(String.format("Unsupported quote currency for pair %s", pair));
    }
}
