package com.aa.binarb.service.dexrt.api.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DexrtRequest {
    @JsonProperty(value = "operation", required = true)
    private String operation; // "subscribe"

    @JsonProperty(value = "strategy_type", required = true)
    private String strategyType;

    @JsonProperty(value = "instruments", required = true)
    private List<InstrumentRequest> instruments;

    @JsonProperty(value = "clientTokenId")
    private String clientTokenId; // todo later
}
