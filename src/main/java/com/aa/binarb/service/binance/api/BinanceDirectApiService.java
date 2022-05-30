package com.aa.binarb.service.binance.api;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.exception.NonUniqueObjectException;
import com.aa.binarb.exception.ObjectNotFoundException;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.binance.dto.WithdrawInitResponse;
import com.aa.ira.common.ntp.NtpDateProvider;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.binary.Hex;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import javax.annotation.PostConstruct;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@RequiredArgsConstructor
@Service
public class BinanceDirectApiService {
    private final RestTemplate binanceDirectApiRestTemplate;

    private RestCaller restCaller;

    @Value("${binance.endpoint}")
    private String ENDPOINT;

    @Value("${binance.apikey}")
    private String API_KEY;

    @Value("${binance.secretkey}")
    private String SECRET_KEY;

    private HttpHeaders headers;

    @PostConstruct
    private void postConstruct(){
        restCaller = new RestCaller(binanceDirectApiRestTemplate);
        headers = new HttpHeaders();
        headers.add("X-MBX-APIKEY", API_KEY);
    }

//    private final ScheduledExecutorService executorService = Executors.newScheduledThreadPool(1);

    public WithdrawInitResponse requestWithdraw(String withdrawOrderId, String coin, String address, double amount) {
        LinkedHashMap<String, Object> parameters = new LinkedHashMap<>(Map.of("coin", coin,
                "network", "BSC", // todo check if 'BSC' fine
                "withdrawOrderId", withdrawOrderId,
                "amount", amount,
                "address", address,
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/capital/withdraw/apply";

        signParams(parameters);

        return restCaller.callForObject(url, HttpMethod.POST, headers, parameters, WithdrawInitResponse.class);
    }

    public WithdrawHistoryObject getWithdrawUpdate(String withdrawOrderId) {
        LinkedHashMap<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "withdrawOrderId", withdrawOrderId,
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/capital/withdraw/history";
        signParams(parameters);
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

    private void signParams(LinkedHashMap<String, Object> params) {
        String totalParams = getTotalParams(params);
        String signature = getSignature(totalParams, SECRET_KEY);

        params.put("signature", signature);
    }

    private String getSignature(String data, String key) {
        byte[] hmacSha256;
        try {
            SecretKeySpec secretKeySpec = new SecretKeySpec(key.getBytes(), "HmacSHA256");
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(secretKeySpec);
            hmacSha256 = mac.doFinal(data.getBytes());
        } catch (Exception var5) {
            throw new RuntimeException("Failed to calculate hmac-sha256", var5);
        }
        return Hex.encodeHexString(hmacSha256);
    }



    private String getTotalParams(LinkedHashMap<String, Object> params) {
        StringBuilder builder = new StringBuilder();
        for(Map.Entry<String, Object> entry : params.entrySet()) {
            builder.append(entry.getKey());
            builder.append("=");
            builder.append(entry.getValue());
            builder.append("&");
        }

        builder.setLength(builder.length() - 1);
        return builder.toString();
    }

}
