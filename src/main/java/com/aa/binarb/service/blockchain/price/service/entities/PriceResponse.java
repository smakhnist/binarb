package com.aa.binarb.service.blockchain.price.service.entities;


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
public class PriceResponse {
    long time;
    Double askPrice;
    Double bidPrice;
    String pair;
    String dex;
    List<String> askPath;
    List<String> bidPath;
    List<Pair> askPairs;
    List<Pair> bidPairs;
    double amount;
}
