package com.aa.binarb.util;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@AllArgsConstructor
@EqualsAndHashCode
public class Triple<V1, V2, V3> {
    private V1 v1;
    private V2 v2;
    private V3 v3;
}
