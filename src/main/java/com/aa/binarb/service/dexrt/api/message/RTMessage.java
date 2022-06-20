package com.aa.binarb.service.dexrt.api.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        property = "messageType")
@JsonSubTypes({
        @JsonSubTypes.Type(value = DexOfferRT.class, name = "quote"),
        @JsonSubTypes.Type(value = RTErrorMessage.class, name = "error"),
        @JsonSubTypes.Type(value = RTWelcomeMessage.class, name = "welcome"),
        @JsonSubTypes.Type(value = RTSystemTaskMessage.class, name = "system")
})
public abstract class RTMessage {
    @JsonProperty
    private String messageType;
}
