package com.aa.binarb.service.binance.api;

import java.util.List;
import java.util.Map;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.exception.NonUniqueObjectException;
import com.aa.binarb.exception.ObjectNotFoundException;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.binance.dto.WithdrawInitResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import javax.annotation.PostConstruct;

@RequiredArgsConstructor
@Service
public class BinanceDirectApiService {
    private final RestTemplate binanceDirectApiRestTemplate;

    private RestCaller restCaller;

    @PostConstruct
    private void postConstruct(){
        restCaller = new RestCaller(binanceDirectApiRestTemplate);
    }

//    private final ScheduledExecutorService executorService = Executors.newScheduledThreadPool(1);

    public WithdrawInitResponse requestWithdraw(String withdrawOrderId, String coin, String address, double amount) {
        Map<String, Object> parameters = Map.of("coin", coin,
                "network", "BSC", // todo check if 'BSC' fine
                "withdrawOrderId", withdrawOrderId,
                "amount", amount,
                "address", address,
                "timestamp", System.currentTimeMillis());

        final String url = "/sapi/v1/capital/withdraw/apply";
        HttpHeaders headers = new HttpHeaders(); // todo add API key
        return restCaller.callForObject(url, HttpMethod.POST, headers, parameters, WithdrawInitResponse.class);
    }

    public WithdrawHistoryObject getWithdrawUpdate(String withdrawOrderId) {
        Map<String, Object> parameters = Map.of(
                "withdrawOrderId", withdrawOrderId,
                "timestamp", System.currentTimeMillis());

        final String url = "/sapi/v1/capital/withdraw/history";
        HttpHeaders headers = new HttpHeaders(); // todo add API key
        List<WithdrawHistoryObject> withdrawHistoryObjectList = restCaller.callForObject(url, HttpMethod.GET, headers, parameters, List.class);
        if (!withdrawHistoryObjectList.isEmpty()) {
            if (withdrawHistoryObjectList.size() == 1) {
                return withdrawHistoryObjectList.get(0);
            } else {
                throw new NonUniqueObjectException(String.format("There are multiple WithdrawHistoryObject for withdrawOrderId '%s'", withdrawOrderId));
            }
        } else {
            throw new ObjectNotFoundException(String.format("WithdrawHistoryObject for withdrawOrderId '%s' is not found", withdrawOrderId));
        }
    }
}
