package com.aa.binarb.domain;

import java.util.Date;
import java.util.List;
import java.util.Objects;

import com.aa.binarb.service.blockchain.price.service.entities.Pair;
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
    @JsonIgnore
    private DexInfo dexInfo;
    private Date createdDate;

    private Date primaryDexTime;
    private double primaryDexBid;
    private double primaryDexAsk;
    private double primaryDexBidSize;
    private double primaryDexAskSize;

    @JsonIgnore
    private List<Pair> primaryDexPairs;

    @JsonIgnore
    private List<String> primaryDexBidPath;
    @JsonIgnore
    private List<String> primaryDexAskPath;
    @JsonIgnore
    private List<Pair> primaryDexAskPairs;
    @JsonIgnore
    private List<Pair> primaryDexBidPairs;

    private Date benchmarkTime;
    private double benchmarkBid;
    private double benchmarkAsk;
    private double benchmarkBidSize;
    private double benchmarkAskSize;

    public double calculateAndGetDiffPercent() {
        double diff = benchmarkBid - primaryDexAsk;
        return 100.0 * diff / benchmarkBid;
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
