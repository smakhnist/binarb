package com.aa.binarb.service.swap.multidex;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class MultiDexPriceResponse {
    long time;
    Double askPrice;
    Double bidPrice;
    String pair;
    List<DexPathItem> askPath;
    List<DexPathItem> bidPath;
    double amount;
}
