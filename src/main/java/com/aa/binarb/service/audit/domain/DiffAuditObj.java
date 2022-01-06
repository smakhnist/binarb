package com.aa.binarb.service.audit.domain;

import com.aa.binarb.domain.PriceRecord;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiffAuditObj {
    private PriceRecord priceRecord;
    private double diffPercent;
    private double inOutSpreadPercent;
    private double benchmarkSpreadPercent;
}
