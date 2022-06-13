package com.aa.binarb.service.databank.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.ToString;

import java.util.List;

@Data
@ToString
public class ClientRequestVO {
    @JsonProperty(value = "operation")
    private String operation;
    @JsonProperty(value = "apikey")
    private String apikey;
    @JsonProperty(value = "symbols")
    private List<String> symbolsAsStrings; // exchange:instrument
    @JsonProperty(value = "exchanges")
    private List<String> exchanges; // exchange
    @JsonProperty(value = "requestId")
    private Long clientRequestId; // todo later
}