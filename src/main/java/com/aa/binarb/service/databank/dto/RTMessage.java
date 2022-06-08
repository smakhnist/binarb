package com.aa.binarb.service.databank.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = RTQuotesMessage.class, name = "quotes"),
        @JsonSubTypes.Type(value = RTErrorMessage.class, name = "error"),
        @JsonSubTypes.Type(value = RTWelcomeMessage.class, name = "welcome"),
})
public abstract class RTMessage {
    @JsonProperty
    private String type;
}
