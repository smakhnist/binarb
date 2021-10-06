package com.aa.binarb.service.pancake.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.Date;

@Data
@NoArgsConstructor
@ToString
public class PancakePriceResponse {
    Double price;
    String error;
    String reason;
    String version;
}
