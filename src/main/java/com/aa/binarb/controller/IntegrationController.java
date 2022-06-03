package com.aa.binarb.controller;


import java.util.Date;

import com.aa.binarb.service.swap.BinanceExchangeManager;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.ExchangeResponse;
import com.aa.ira.pure.execution.api.OrderStatus;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
    private final BinanceExchangeManager binanceExchangeManager;

    @PostMapping("/binance-exchange-acknowledgment")
    private void binanceOrderAcknowledgment(@RequestBody ExchangeResponse exchangeResponse) {
        log.info("Binance Exchange Acknowledgment accepted {}", exchangeResponse);
        binanceExchangeManager.handleExchangeResponse(exchangeResponse);

    }
}
