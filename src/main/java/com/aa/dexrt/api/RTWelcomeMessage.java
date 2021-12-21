package com.aa.dexrt.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
public class RTWelcomeMessage implements RTMessage {
    public static final String WELCOME_MESSAGE_TYPE = "welcome";

    @JsonProperty("messageType")
    private String messageType;

    @JsonProperty("info")
    private String welcomeInfo;

    @JsonProperty("version")
    private String version;
}
