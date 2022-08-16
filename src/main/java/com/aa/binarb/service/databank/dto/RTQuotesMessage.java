package com.aa.binarb.service.databank.dto;

import lombok.Data;

@Data
public class RTQuotesMessage extends RTMessage{
    DatabankQuote data;
    String symbol;
    long departureTime;
}
