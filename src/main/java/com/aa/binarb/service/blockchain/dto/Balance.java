package com.aa.binarb.service.blockchain.dto;

import lombok.Builder;
import lombok.Data;
import lombok.ToString;

@Data
@ToString
@Builder
public class Balance {
    private String name;
    private Double balance;
    private double requiredBalance;
}
