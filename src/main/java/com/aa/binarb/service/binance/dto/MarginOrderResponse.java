package com.aa.binarb.service.binance.dto;

import com.aa.binarb.service.binance.OrderStatus;
import com.aa.ira.pure.execution.api.OrderSide;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.springframework.core.annotation.Order;

import java.util.List;

@Data
@NoArgsConstructor
@ToString
public class MarginOrderResponse {
    String symbol;
    long orderId;
    String clientOrderId;
    double price;
    double origQty;
    double executedQty;
    double cummulativeQuoteQty;
    OrderStatus status;
    TimeInForceType timeInForce;
    OrderType type;
    OrderSide side;
    Double marginBuyBorrowAmount;
    String marginBuyBorrowAsset;
    boolean isIsolated;
    List<OrderFill> fills;

}
