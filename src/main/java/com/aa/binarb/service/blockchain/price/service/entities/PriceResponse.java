package com.aa.binarb.service.blockchain.price.service.entities;


import java.util.List;
import java.util.Objects;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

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

    public boolean hasPriceChanged(PriceResponse priceResponse){
        if (priceResponse == null){
            return true;
        }

        return !Objects.equals(priceResponse.getAskPrice(), askPrice)
                || !Objects.equals(priceResponse.getBidPrice(), bidPrice)
                || !Objects.equals(priceResponse.getAmount(), amount);
    }
}
