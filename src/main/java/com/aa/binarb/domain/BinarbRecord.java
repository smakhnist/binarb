package com.aa.binarb.domain;

import lombok.Builder;
import lombok.Data;

import java.util.Date;

@Data
@Builder
public class BinarbRecord {
    private Date time;
    private Double pancakeBid;
    private double pancakeAsk;
    private double binanceBid;
    private double binanceAsk;
}
