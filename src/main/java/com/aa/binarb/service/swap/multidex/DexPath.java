package com.aa.binarb.service.swap.multidex;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.InstrumentKey;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class DexPath {
    InstrumentKey instrumentKey;
    String tokenFrom;
    String tokenTo;
    String coinFrom;
    String coinTo;
    DexInfo dex;
    String pair;
}