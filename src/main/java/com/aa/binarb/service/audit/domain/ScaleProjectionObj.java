package com.aa.binarb.service.audit.domain;

import java.util.List;

import com.aa.binarb.service.dex.dto.DexPriceResponse;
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
    private List<DexPriceResponse> offerList;
}
