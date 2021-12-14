package com.aa.binarb.domain;

import java.util.Date;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceRecord {
    @JsonIgnore
    private String instrument;
    private Date createdDate;

    private Date primaryDexAskTime;
    private Date primaryDexBidTime;
    private Double primaryDexBid;
    private double primaryDexAsk;
    private Double primaryDexBidSize;
    private double primaryDexAskSize;

    private Date requestPrimaryDexAskTime;
    private Date requestPrimaryDexBidTime;

    private Date benchmarkTime;
    private double benchmarkBid;
    private Double benchmarkAsk;
    private double benchmarkBidSize;
    private Double benchmarkAskSize;

    public double calculateAndGetDiffPercent() {
        double diff = benchmarkBid - primaryDexAsk;
        return 100.0 * diff / benchmarkBid;
    }

    public double calculatePrimarySpreadPercent() {
        double diff = primaryDexAsk - primaryDexBid;
        return 100.0 * diff / primaryDexAsk;
    }

    public boolean hasChanged(PriceRecord prevRecord) {
        if (prevRecord == null){
            return true;
        } else {
            return !Objects.equals(prevRecord.getPrimaryDexBid(), primaryDexBid) ||
                   !Objects.equals(prevRecord.getPrimaryDexAsk(), primaryDexAsk) ||
                   !Objects.equals(prevRecord.getBenchmarkBid(), benchmarkBid) ||
                   !Objects.equals(prevRecord.getBenchmarkAsk(), benchmarkAsk);
        }
    }
}
