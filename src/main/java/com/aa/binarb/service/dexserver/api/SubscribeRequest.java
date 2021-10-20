package com.aa.binarb.service.dexserver.api;

import java.util.List;

import com.aa.binarb.service.dexserver.RequestType;
import lombok.Getter;
import lombok.Setter;

@Getter
public class SubscribeRequest {
    private final List<Pair> pairs;
    private final RequestType requestType;
    private final SubscribedCallback callback;
    @Setter
    private boolean registered;

    public SubscribeRequest(List<Pair> pairs, RequestType requestType, SubscribedCallback callback) {
        this.pairs = pairs;
        this.requestType = requestType;
        this.callback = callback;
    }
}
