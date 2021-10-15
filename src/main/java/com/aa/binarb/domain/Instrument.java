package com.aa.binarb.domain;

import lombok.Data;
import org.springframework.data.annotation.Id;

@Data
public class Instrument {
    @Id
    private String id;

    private String pair;

    private String primaryDexTokenId;
    private String benchmarkDexTokenId; // for dex vs dex
}
