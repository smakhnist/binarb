package com.aa.binarb.service.transfer;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.transfer.dto.TransferResponse;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TransferService {
    private final RestCallerService restCallerService;

    @Value("${transfer.service.endpoint}")
    private String SERVICE_ENDPOINT;

    @Value("${binarb.transactions.gas.limit}")
    private String GAS_LIMIT;

    @Value("${binarb.transactions.gas.price}")
    private String GAS_PRICE;

    public TransferResponse transfer(String recipient, String tokenId, double amount) {
        String url = NetUtil.buildUrl(SERVICE_ENDPOINT, "transfer");

        Map<String, Object> params = new HashMap<>();
        params.put("recipient", recipient);
        params.put("token_id", tokenId);
        params.put("amount", String.valueOf(amount));
        params.put("gas_limit", String.valueOf(GAS_LIMIT));
        params.put("gas_price", String.valueOf(GAS_PRICE));

        return restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, TransferResponse.class);
    }


}
