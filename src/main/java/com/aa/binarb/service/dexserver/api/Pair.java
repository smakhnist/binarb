package com.aa.binarb.service.dexserver.api;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

@Getter
@AllArgsConstructor
@EqualsAndHashCode(exclude = { "name" })
public class Pair {
    private String name;
    private String tokenId;
    private String currency;
    private double amount;
}
