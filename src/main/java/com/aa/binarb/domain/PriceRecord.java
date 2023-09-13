package com.aa.binarb.domain;

import com.aa.binarb.service.priceaggregator.dto.PriceQuote;
import com.aa.dexrt.api.DexOfferRT;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceRecord {
    private DexOfferRT primaryDexOfferRT;
    private Map<Exchange, PriceQuote> benchmarkQuotes;
    private Boolean isPrimaryUpdate;
    private Date createdDate;
    private Date dexOfferDate;
    private Date benchmarkDate;
}
