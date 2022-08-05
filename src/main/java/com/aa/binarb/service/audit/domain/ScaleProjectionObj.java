package com.aa.binarb.service.audit.domain;


import com.aa.binarb.service.dexrt.api.entity.PriceResponse;
import com.aa.binarb.service.dexrt.api.message.DexOfferRT;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScaleProjectionObj {
    private double diffPercent;
    private Map<Double, Double> amountToDiffPercent;
    private Map<Double, Double> amountToSpreadPercent;
    private List<DexOfferRT> offerList;
}
