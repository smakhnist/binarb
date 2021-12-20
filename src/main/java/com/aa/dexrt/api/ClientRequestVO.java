package com.aa.dexrt.api;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ClientRequestVO {
    @JsonProperty(value = "operation", required = true)
    private String operation; // "subscribe_ask" / "subscribe_bid" / "ping"

    @JsonProperty(value = "dex")
    private String dex; // "pancakeswap"
    @JsonProperty(value = "pairs")
    private List<String> pairs;
    @JsonProperty(value = "amount")
    private Map<String, Number> amount; // {"BNB" : 0.2, "BUSD" : 100}

    @JsonProperty(value = "requestId")
    private Long clientRequestId; // todo later
}
