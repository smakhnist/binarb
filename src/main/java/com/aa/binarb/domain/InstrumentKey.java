package com.aa.binarb.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@AllArgsConstructor
@Data
public class InstrumentKey {
    private String pair;
    private DexInfo dex;

    @JsonIgnore
    public String toString() {
        return dex.name() + ":" + pair;
    }
}
