package com.aa.ira.pure.execution.api;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;


@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class ExchangeResponse {
    private String requestId;
    private String instrument;
    private String orderId;
    private OrderStatus orderStatus;
    private double filledPrice;
    private double filledQuantity;
    private double amountOut;
    private String exchangeOrderId;
    private String rejectionReason;
}
