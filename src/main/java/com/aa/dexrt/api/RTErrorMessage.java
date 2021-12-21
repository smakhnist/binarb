package com.aa.dexrt.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
public class RTErrorMessage implements RTMessage {
    public static final String ERROR_MESSAGE_TYPE = "error";

    @JsonProperty("messageType")
    private String messageType;

    @JsonProperty(value = "message")
    private String errorMessage;
}
