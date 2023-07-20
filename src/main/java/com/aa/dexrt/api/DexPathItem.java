package com.aa.dexrt.api;

import com.aa.binarb.domain.DexInfo;
import com.aa.binarb.domain.DexPair;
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
    DexPair dexPair;
    String tokenFrom;
    String tokenTo;
    List<String> tokensPath;
    List<Integer> fees;
}