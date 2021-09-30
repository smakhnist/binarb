package com.aa.binarb.service.pancake.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class TokenInfoResponse {
    TokenInfo info;
    String error;
    String reason;
    String version;
}