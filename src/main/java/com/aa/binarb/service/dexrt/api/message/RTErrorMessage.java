package com.aa.binarb.service.dexrt.api.message;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Getter
@NoArgsConstructor
@ToString
public class RTErrorMessage extends RTMessage {

    @JsonProperty(value = "message")
    private String errorMessage;

    public RTErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
}
