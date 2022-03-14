package com.aa.dexrt.api;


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
public class DexPriceResponse {
    long time;
    Double askPrice;
    Double bidPrice;
    List<String> askPath;
    List<String> bidPath;
    double amount;
    long requestTime;
}
