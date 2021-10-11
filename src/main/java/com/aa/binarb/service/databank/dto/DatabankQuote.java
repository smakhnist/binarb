package com.aa.binarb.service.databank.dto;

import java.util.Date;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class DatabankQuote {
    Date time;
    Date localTime;
    double bid;
    double ask;
    double bidSize;
    double askSize;
}
