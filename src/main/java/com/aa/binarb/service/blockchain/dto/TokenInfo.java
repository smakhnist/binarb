package com.aa.binarb.service.blockchain.dto;

import com.aa.binarb.domain.DexInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigInteger;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@ToString
public class TokenInfo {
    int decimals;
    String symbol;
    String tokenId;
    boolean isTokenTransferFee;
    Map<DexInfo, BigInteger> allowances;
}
