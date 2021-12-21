package com.aa.dexrt.api.request;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DexrtRequest {
    @JsonProperty(value = "operation", required = true)
    private String operation; // "subscribe_ask" / "subscribe_bid" / "subscribe_bid_ask" / "ping"

    @JsonProperty(value = "instruments", required = true)
    private List<InstrumentRequest> instruments;

    @JsonProperty(value = "clientTokenId")
    private String clientTokenId; // todo later
}
