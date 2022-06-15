package com.aa.binarb.service.audit.domain;


import java.util.List;
import java.util.Map;


import com.aa.binarb.service.dexrt.api.entity.PriceResponse;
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
    private Map<Double, Double> amountToSpreadPercent;
    private List<PriceResponse> offerList;
}
