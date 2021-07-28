package com.aa.binarb.service.pancake.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class PancakeToken {
    String name;
    String symbol;
    double price;
    double price_BNB;
}
