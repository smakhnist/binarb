package com.aa.binarb.controller;


import java.util.Date;

import com.aa.binarb.controller.integration.pureexecution.ExchangeResponse;
import com.aa.binarb.controller.integration.pureexecution.OrderStatus;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.Mapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/binarb/integration")
@Slf4j
public class IntegrationController {
    private final SwapPositionRepository swapPositionRepository;
    private final SwapTransactionRepository swapTransactionRepository;

    @PostMapping("/binance-exchange-acknowledgment")
    private void binanceOrderAcknowledgment(@RequestBody ExchangeResponse exchangeResponse) {
        log.info("Binance Exchange Acknowledgment accepted {}", exchangeResponse);
        SwapTransaction binanceExitTransaction = swapTransactionRepository.getById(exchangeResponse.getRequestId());

        binanceExitTransaction.setInstrumentName(exchangeResponse.getInstrument());
        binanceExitTransaction.setActualAmountOut(exchangeResponse.getFilledQuantity());
        binanceExitTransaction.setExecutionPrice(exchangeResponse.getFilledPrice());
        binanceExitTransaction.setErrorReason(exchangeResponse.getRejectionReason());
        binanceExitTransaction.setFinishDate(new Date());
        TransactionStatus transactionStatus = exchangeResponse.getOrderStatus() == OrderStatus.FILLED ? TransactionStatus.FINISHED : TransactionStatus.ERROR;
        binanceExitTransaction.setStatus(transactionStatus);

        SwapPosition swapPosition = swapPositionRepository.getById(binanceExitTransaction.getPositionId());
        PositionStatus newPositionStatus = (transactionStatus == TransactionStatus.FINISHED) ? PositionStatus.BINANCE_EXCHANGE_DONE : PositionStatus.BINANCE_EXCHANGE_FAILED;
        swapPositionRepository.save(swapPosition);
    }
}
