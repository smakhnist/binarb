package com.aa.binarb.domain;

import com.aa.binarb.service.dexrt.api.entity.Pair;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.List;
import java.util.Objects;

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
    private Date primaryDexRTDepartureTime;
    private double primaryDexBid;
    private double primaryDexAsk;
    private double primaryDexBidSize;
    private double primaryDexAskSize;
    private Long primaryDexLatestChangeBlockNumber;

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
    private Date benchmarkLocalTime;
    private double benchmarkBid;
    private double benchmarkAsk;
    private double benchmarkBidSize;
    private double benchmarkAskSize;

    private Date benchmarkDepartureTime;
    private Boolean isPrimaryUpdate;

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
