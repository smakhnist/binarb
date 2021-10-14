package com.aa.binarb.domain;

import java.util.Date;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceRecord {
    private String instrument;
    private Date primaryDexTime;
    private Double primaryDexBid;
    private double primaryDexAsk;
    private Double primaryDexBidSize;
    private double primarydexAskSize;
    private double benchmarkBid;
    private double benchmarkAsk;
    private double benckmarkBidSize;
    private double benchmarkAskSize;
    private Date benchmarkTime;
}
