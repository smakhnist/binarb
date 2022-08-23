package com.aa.binarb.service.swap.multidex;

import com.aa.binarb.domain.IDexOfferLevel;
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
public class MultiDexOfferLevel implements IDexOfferLevel {
    private double amount;
    private double bid;
    private double ask;
    private List<DexPathItem> bidPath;
    private List<DexPathItem> askPath;
}
