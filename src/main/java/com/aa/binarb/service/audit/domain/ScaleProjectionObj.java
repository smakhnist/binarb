package com.aa.binarb.service.audit.domain;


import java.util.Map;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScaleProjectionObj {
    private double diffPercent;
    private Map<Double, Double> amountToDiffPercent;
    //private List<DexPriceResponse> offerList;
}
