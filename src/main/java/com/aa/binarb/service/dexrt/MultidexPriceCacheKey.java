package com.aa.binarb.service.dexrt;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@AllArgsConstructor
@Data
@EqualsAndHashCode
public class MultidexPriceCacheKey {
    String pair;
    double amount;
}
