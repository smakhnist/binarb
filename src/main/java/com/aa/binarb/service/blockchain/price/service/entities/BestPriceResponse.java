package com.aa.binarb.service.blockchain.price.service.entities;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class BestPriceResponse {
    List<String> bestPath;
    double bestPrice;
    List<Pair> pairs;
}
