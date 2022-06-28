package com.aa.binarb.service.databank.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.Date;

@Data
@NoArgsConstructor
@ToString
public class DatabankQuote {
    long time;
    long localTime;
    double bid;
    double ask;
    double bidSize;
    double askSize;
}
