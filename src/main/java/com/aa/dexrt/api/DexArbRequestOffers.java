package com.aa.dexrt.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;


@Data
@AllArgsConstructor
@NoArgsConstructor
@ToString
public class DexArbRequestOffers {
    String pair;
    String tokenId;
    double amount;
}
