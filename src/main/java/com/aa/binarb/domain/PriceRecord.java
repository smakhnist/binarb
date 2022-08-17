package com.aa.binarb.domain;

import com.aa.binarb.service.databank.dto.DatabankQuote;
import com.aa.binarb.service.dexrt.api.entity.Pair;
import com.aa.dexrt.api.DexOfferRT;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.List;
import java.util.Objects;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceRecord {
    private DexOfferRT primaryDexOfferRT;
    private DatabankQuote benchmarkQuote;
    private Boolean isPrimaryUpdate;
    private Date createdDate;
    private Date dexOfferDate;
    private Date benchmarkDate;
}
