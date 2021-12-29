package com.aa.binarb.service.blockchain.bscscan;

import java.util.Map;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.blockchain.bscscan.dto.BnbPricePriceResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionByHashResponse;
import com.aa.binarb.service.blockchain.bscscan.dto.GetTransactionReceiptResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
@Slf4j
public class BscscanService {

    private static final int CALL_DELAY_MILLIS = 300; // rate limit is 5 per second. let's use 300 millis

    private final RestCallerService restCallerService;

    @Value("${bscscan.api.url}")
    private String BSCSCAN_API_URL;

    @Value("${bscscan.apikey}")
    private String APIKEY;

    private long lastCall = 0;

    public GetTransactionByHashResponse getTransactionByHash(String txHash) {
        ensureRateLimit();
        Map<String, Object> parameters = Map.of(
                "module", "proxy",
                "action", "eth_getTransactionByHash",
                "txhash", txHash,
                "apikey", APIKEY);
        return restCallerService.callForObject(BSCSCAN_API_URL, HttpMethod.GET, parameters, GetTransactionByHashResponse.class);
    }


    public GetTransactionReceiptResponse getTransactionReceipt(String txHash) {
        ensureRateLimit();
        Map<String, Object> parameters = Map.of(
                "module", "proxy",
                "action", "eth_getTransactionReceipt",
                "txhash", txHash,
                "apikey", APIKEY);
        return restCallerService.callForObject(BSCSCAN_API_URL, HttpMethod.GET, parameters, GetTransactionReceiptResponse.class);
    }

    public BnbPricePriceResponse getBnbPrice() {
        ensureRateLimit();
        Map<String, Object> parameters = Map.of(
                "module", "stats",
                "action", "bnbprice",
                "apikey", APIKEY);
        return restCallerService.callForObject(BSCSCAN_API_URL, HttpMethod.GET, parameters, BnbPricePriceResponse.class);
    }

    private synchronized void ensureRateLimit(){
        try {
            long lastCallDiff = System.currentTimeMillis() - lastCall;
            if (lastCallDiff < CALL_DELAY_MILLIS) {
                Thread.sleep(CALL_DELAY_MILLIS - lastCallDiff);
            }
            lastCall = System.currentTimeMillis();
        } catch (InterruptedException e) {
            log.error("Unexpected InterruptedException: ", e);
        }
    }


}
