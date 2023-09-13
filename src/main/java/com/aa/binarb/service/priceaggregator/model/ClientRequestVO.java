package com.aa.binarb.service.priceaggregator.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.ToString;

import java.util.List;

@Data
@ToString
public class ClientRequestVO {
    @JsonProperty(value = "operation")
    private String operation;
}