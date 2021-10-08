package com.aa.binarb.domain;

import lombok.Data;
import org.springframework.data.annotation.Id;

@Data
public class Instrument {
    @Id
    private String id;

    private String databankInstrument;
    private String primaryDexTokenId;
}
