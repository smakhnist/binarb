package com.aa.binarb.service.swap;

import com.aa.binarb.domain.BinanceExchangeStatus;
import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.service.instruments.InstrumentService;
import com.aa.binarb.util.DecimalUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.ExchangeRequest;
import com.aa.ira.pure.execution.api.ExchangeResponse;
import com.aa.ira.pure.execution.api.OrderSide;
import com.aa.ira.pure.execution.api.OrderStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Service
@RequiredArgsConstructor
public class BinanceExchangeManager {
    @Value("${ira.pure.execution.binance.exchangeAcknowledgmentEndpoint}")
    private String exchangeAcknowledgmentEndpoint;

    @Value("${ira.pure.execution.binance.endpoint}")
    private String pureExecutionEndpoint;

    private final RestTemplate restTemplate;
    private final SwapTransactionRepository swapTransactionRepository;
    private final SwapPositionRepository swapPositionRepository;
    private final InstrumentService instrumentService;

    public void fireBinanceExitTransaction(SwapPosition swapPosition, Instrument instrument) {
        SwapTransaction entryTransaction = swapTransactionRepository.getById(swapPosition.getEntryTransactionId());

        double quantity = DecimalUtil.floor(entryTransaction.getActualAmountOut(), instrument.getBinanceExchangeStepSize());

        SwapTransaction binanceExitOrderTransaction = new SwapTransaction(quantity,null, TransactionType.BINANCE_CEX_EXECUTION,
                swapPosition.getInstrument());
        binanceExitOrderTransaction.setPositionId(swapPosition.getId());
        swapTransactionRepository.save(binanceExitOrderTransaction); // need save cause using id below in ExchangeRequest.builder()

        ExchangeRequest exchangeRequest = ExchangeRequest.builder()
                .requestId(binanceExitOrderTransaction.getId())
                .instrument(swapPosition.getInstrument())
                .quantity(quantity)
                .side(OrderSide.SELL)
                .responseEndpoint(exchangeAcknowledgmentEndpoint)
                .build();
        binanceExitOrderTransaction.setBinanceExchangeRequest(exchangeRequest);
        swapTransactionRepository.save(binanceExitOrderTransaction);

        swapPosition.setExitTransactionId(binanceExitOrderTransaction.getId());
        swapPositionRepository.save(swapPosition);

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Content-Type", "application/json");
            HttpEntity<ExchangeRequest> request = new HttpEntity<>(exchangeRequest, headers);

            String orderId = restTemplate.postForObject(pureExecutionEndpoint, request, String.class);
            ExchangeResponse immediateExchangeResponse = ExchangeResponse.builder().orderId(orderId).build();
            binanceExitOrderTransaction.setStatus(TransactionStatus.IN_PROGRESS);
            binanceExitOrderTransaction.setBinanceExchangeResponse(immediateExchangeResponse);
        } catch (Exception e) {
            binanceExitOrderTransaction.setStatus(TransactionStatus.INTERNAL_ERROR);
            binanceExitOrderTransaction.setErrorReason(e.getMessage());
            swapPosition.setBinanceExchangeStatus(BinanceExchangeStatus.EXCHANGE_FAILED);
        } finally {
            swapTransactionRepository.save(binanceExitOrderTransaction);
        }
    }

    public void handleExchangeResponse(ExchangeResponse exchangeResponse) {
        SwapTransaction swapTransaction = swapTransactionRepository.getById(exchangeResponse.getRequestId());
        swapTransaction.setInstrumentName(exchangeResponse.getInstrument());

        SwapPosition swapPosition = swapPositionRepository.getById(swapTransaction.getPositionId());
        Instrument instrument = instrumentService.getById(swapPosition.getInstrumentId());

        double filledPrice = DecimalUtil.floor(exchangeResponse.getFilledPrice(), instrument.getBinancePriceTickSize());
        swapTransaction.setActualAmountOut(exchangeResponse.getFilledQuantity() * filledPrice);
        swapTransaction.setBinanceExchangeResponse(exchangeResponse);
        swapTransaction.setExecutionPrice(filledPrice);
        swapTransaction.setErrorReason(exchangeResponse.getRejectionReason());
        swapTransaction.setFinishDate(NtpDateProvider.getAsDate());
        TransactionStatus transactionStatus = exchangeResponse.getOrderStatus() == OrderStatus.FILLED ? TransactionStatus.FINISHED : TransactionStatus.ERROR;
        swapTransaction.setStatus(transactionStatus);
        swapTransactionRepository.save(swapTransaction);

        BinanceExchangeStatus newPositionStatus = (transactionStatus == TransactionStatus.FINISHED) ? BinanceExchangeStatus.EXCHANGE_DONE : BinanceExchangeStatus.EXCHANGE_FAILED;
        swapPosition.setBinanceExchangeStatus(newPositionStatus);
        swapPositionRepository.save(swapPosition);
    }
}
