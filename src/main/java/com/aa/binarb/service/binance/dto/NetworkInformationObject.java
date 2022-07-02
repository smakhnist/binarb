package com.aa.binarb.service.binance.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@ToString
public class NetworkInformationObject {
    String coin;
    boolean depositEnable;
    double withdrawIntegerMultiple;
    String network;
}
