package com.aa.dexrt.api;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.InstrumentKey;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class DexPathItem {
    InstrumentKey instrumentKey;
    String tokenFrom;
    String tokenTo;
    List<String> tokensPath;
    DexInfo dex;
}