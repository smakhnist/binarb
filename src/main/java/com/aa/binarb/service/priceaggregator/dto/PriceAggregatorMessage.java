package com.aa.binarb.service.priceaggregator.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = PriceAggregatorQuotesMessage.class, name = "quotes"),
        @JsonSubTypes.Type(value = PriceAggregatorErrorMessage.class, name = "error"),
        @JsonSubTypes.Type(value = PriceAggregatorWelcomeMessage.class, name = "welcome"),
})
public abstract class PriceAggregatorMessage {
    @JsonProperty
    private String type;
}
