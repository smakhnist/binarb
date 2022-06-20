package com.aa.binarb.service.dexrt.api.message;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Getter
@NoArgsConstructor
@ToString
public class RTSystemTaskMessage extends RTMessage {

    private String message;

    public RTSystemTaskMessage(String message) {
        this.message = message;
    }
}