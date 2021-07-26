package com.aa.binarb.service.databank.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.Date;

@Data
@NoArgsConstructor
@ToString
public class DatabankTrade {
    Date time;
    Date localTime;
    double price;
    double size;
    char side;
    String tradeId;
}
