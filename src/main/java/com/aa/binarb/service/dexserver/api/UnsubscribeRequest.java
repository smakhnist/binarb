package com.aa.binarb.service.dexserver.api;

import java.util.List;

import com.aa.binarb.service.dexserver.RequestType;
import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public class UnsubscribeRequest {
    private final List<Pair> pairs;
    private final RequestType requestType;
}
