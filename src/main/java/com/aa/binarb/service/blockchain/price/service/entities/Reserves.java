package com.aa.binarb.service.blockchain.price.service.entities;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.math.BigInteger;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class Reserves {
    BigInteger reserve0;
    BigInteger reserve1;
}
