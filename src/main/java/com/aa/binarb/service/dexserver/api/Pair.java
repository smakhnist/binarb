package com.aa.binarb.service.dexserver.api;

import lombok.Getter;

@Getter
public class Pair {
    private String name;
    private String tokenId;
    private String currency;
    private double amount;
}
