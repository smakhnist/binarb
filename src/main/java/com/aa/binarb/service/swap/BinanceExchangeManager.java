package com.aa.binarb.service.swap;

import com.aa.binarb.domain.Instrument;
import com.aa.binarb.domain.PositionStatus;
import com.aa.binarb.domain.SwapPosition;
import com.aa.binarb.domain.transaction.SwapTransaction;
import com.aa.binarb.domain.transaction.TransactionStatus;
import com.aa.binarb.domain.transaction.TransactionType;
import com.aa.binarb.repository.InstrumentRepository;
import com.aa.binarb.repository.SwapPositionRepository;
import com.aa.binarb.repository.SwapTransactionRepository;
import com.aa.binarb.util.DecimalUtil;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.ExchangeRequest;
import com.aa.ira.pure.execution.api.ExchangeResponse;
import com.aa.ira.pure.execution.api.FilledInfo;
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
    private final InstrumentRepository instrumentRepository;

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
            swapPosition.setPositionStatus(PositionStatus.BINANCE_EXCHANGE_FAILED);
        } finally {
            swapTransactionRepository.save(binanceExitOrderTransaction);
        }
    }

    public void handleExchangeResponse(ExchangeResponse exchangeResponse) {
        SwapTransaction swapTransaction = swapTransactionRepository.getById(exchangeResponse.getRequestId());
        swapTransaction.setInstrumentName(exchangeResponse.getInstrument());

        SwapPosition swapPosition = swapPositionRepository.getById(swapTransaction.getPositionId());
        Instrument instrument = instrumentRepository.getById(swapPosition.getInstrumentId());

        swapTransaction.setActualAmountOut(calculateAmountOut(exchangeResponse.getFilledInfoList(), instrument.getBinancePriceTickSize()));

        double filledPrice = swapTransaction.getActualAmountOut() / exchangeResponse.getFilledQuantity();
        swapTransaction.setBinanceExchangeResponse(exchangeResponse);
        swapTransaction.setExecutionPrice(filledPrice);
        swapTransaction.setErrorReason(exchangeResponse.getRejectionReason());
        swapTransaction.setFinishDate(NtpDateProvider.getAsDate());
        TransactionStatus transactionStatus = exchangeResponse.getOrderStatus() == OrderStatus.FILLED ? TransactionStatus.FINISHED : TransactionStatus.ERROR;
        swapTransaction.setStatus(transactionStatus);
        swapTransactionRepository.save(swapTransaction);

        PositionStatus newPositionStatus = (transactionStatus == TransactionStatus.FINISHED) ? PositionStatus.BINANCE_EXCHANGE_DONE : PositionStatus.BINANCE_EXCHANGE_FAILED;
        swapPosition.setPositionStatus(newPositionStatus);
        swapPositionRepository.save(swapPosition);
    }

    private double calculateAmountOut(List<FilledInfo> filledInfoList, double tickSize) {
        double amountOut = 0;
        for (FilledInfo filledInfo : filledInfoList) {
            double filledPrice = DecimalUtil.floor(filledInfo.getFilledPrice(), tickSize);
            // Not sure if we should subtract the tickSize. But binance sometimes rounds with subtracting one tick
            // e.g. price 0.008344737 binance round to 0.00833
            // but price 0.008353386 rounds to 0.00835
            filledPrice = filledPrice - tickSize;
            amountOut += filledPrice * filledInfo.getFiiledQuantity();
        }
        return amountOut;
    }
}
