package com.aa.binarb.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceRecord {
    private Date time;
    private Double primaryDexBid;
    private double primaryDexAsk;
    private double benchmarkBid;
    private double benchmarkAsk;
}
