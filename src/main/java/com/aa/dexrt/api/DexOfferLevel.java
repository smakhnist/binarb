package com.aa.dexrt.api;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
@ToString
public class DexOfferLevel {
    private double amount;
    private double price;
    private List<DexPathItem> path;
    long blockNumber;
    List<Long> blockNumberPairs;

}
