package com.aa.binarb.util;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@AllArgsConstructor
@EqualsAndHashCode
public class Tuple<V1, V2> {
    private V1 v1;
    private V1 v2;
}
