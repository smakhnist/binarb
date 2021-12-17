package com.aa.binarb.controller.integration.pureexecution;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Builder
@AllArgsConstructor
@Getter
@Setter
@ToString
public class ExchangeRequest {
    @JsonProperty(required = true)
    private String requestId;
    @JsonProperty(required = true)
    private String instrument;
    @JsonProperty(required = true)
    private OrderSide side;
    @JsonProperty(required = true)
    private String responseEndpoint;
    @JsonProperty(required = true)
    private Double quantity;
}
