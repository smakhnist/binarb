package com.aa.binarb.service.dexrt.api.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Getter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@ToString
public class RTWelcomeMessage extends RTMessage {
    @JsonProperty("info")
    private String welcomeInfo;

    @JsonProperty("version")
    private String version;
}
