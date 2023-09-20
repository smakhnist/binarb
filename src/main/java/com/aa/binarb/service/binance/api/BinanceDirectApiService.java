package com.aa.binarb.service.binance.api;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.exception.NonUniqueObjectException;
import com.aa.binarb.exception.ObjectNotFoundException;
import com.aa.binarb.service.binance.dto.AccountInformationObject;
import com.aa.binarb.service.binance.dto.AllCoinsInformationObject;
import com.aa.binarb.service.binance.dto.CrossMarginDataObject;
import com.aa.binarb.service.binance.dto.DepositHistoryObject;
import com.aa.binarb.service.binance.dto.ExchangeInfoObject;
import com.aa.binarb.service.binance.dto.OrderResponse;
import com.aa.binarb.service.binance.dto.MarginTransferType;
import com.aa.binarb.service.binance.dto.MaxBorrowable;
import com.aa.binarb.service.binance.dto.OrderType;
import com.aa.binarb.service.binance.dto.LoanRepayRecords;
import com.aa.binarb.service.binance.dto.SideEffectType;
import com.aa.binarb.service.binance.dto.WithdrawHistoryObject;
import com.aa.binarb.service.binance.dto.WithdrawInitResponse;
import com.aa.ira.common.ntp.NtpDateProvider;
import com.aa.ira.pure.execution.api.OrderSide;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.binary.Hex;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestTemplate;

import javax.annotation.PostConstruct;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class BinanceDirectApiService {
    private final RestTemplate binanceDirectApiRestTemplate;

    private final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private RestCaller restCaller;

    @Value("${binance.endpoint}")
    private String ENDPOINT;

    @Value("${binance.apikey}")
    private String API_KEY;

    @Value("${binance.secretkey}")
    private String SECRET_KEY;

    private HttpHeaders headers;


    @PostConstruct
    private void postConstruct() {
        restCaller = new RestCaller(binanceDirectApiRestTemplate);
        headers = new HttpHeaders();
        headers.add("X-MBX-APIKEY", API_KEY);
        OBJECT_MAPPER.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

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

    public AccountInformationObject getAccountInfo() {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/api/v3/account";
        signParams(parameters);
        return restCaller.callForObject(url, HttpMethod.GET, headers, parameters, AccountInformationObject.class);
    }

    public List<CrossMarginDataObject> getCrossMarginInfo() {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "timestamp", NtpDateProvider.getAsLong()));
        final String url = ENDPOINT + "/sapi/v1/margin/crossMarginData";
        signParams(parameters);
        List<Map<String, Object>> marginInfoMap = restCaller.callForObject(url, HttpMethod.GET, headers, parameters, List.class);
        return OBJECT_MAPPER.convertValue(marginInfoMap, new TypeReference<>() {});
    }

    public ExchangeInfoObject getExchangeInfo() {
        final String url = ENDPOINT + "/api/v3/exchangeInfo";
        return restCaller.callForObject(url, HttpMethod.GET, new HttpHeaders(), Collections.emptyMap(), ExchangeInfoObject.class);
    }

    public List<AllCoinsInformationObject> getCoins() {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/capital/config/getall";
        signParams(parameters);
        List<Map<String, Object>> allCoinsListMap = restCaller.callForObject(url, HttpMethod.GET, headers, parameters, List.class);
        return OBJECT_MAPPER.convertValue(allCoinsListMap, new TypeReference<>() {});
    }

    public WithdrawHistoryObject getWithdrawUpdate(String withdrawOrderId) {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "withdrawOrderId", withdrawOrderId,
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/capital/withdraw/history";
        signParams(parameters);
        List<Map<String, Object>> withdrawHistoryObjectListMap = restCaller.callForObject(url, HttpMethod.GET, headers, parameters, List.class);
        List<WithdrawHistoryObject> withdrawHistoryObjectList = OBJECT_MAPPER.convertValue(withdrawHistoryObjectListMap, new TypeReference<>() {});

        if (!CollectionUtils.isEmpty(withdrawHistoryObjectList)) {
            if (withdrawHistoryObjectList.size() == 1) {
                return withdrawHistoryObjectList.get(0);
            } else {
                throw new NonUniqueObjectException(String.format("There are multiple WithdrawHistoryObject for withdrawOrderId '%s'", withdrawOrderId));
            }
        } else {
            throw new ObjectNotFoundException(String.format("WithdrawHistoryObject for withdrawOrderId '%s' is not found", withdrawOrderId));
        }
    }

    public long loan(String coin, double amount) {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "asset", coin,
                "amount", amount,
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/margin/loan";

        signParams(parameters);
        Map<String, Long> response = restCaller.callForObject(url, HttpMethod.POST, headers, parameters, Map.class);

        return response.get("tranId");
    }

    public LoanRepayRecords loanRecords(String coin, long tranId) {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "asset", coin,
                "txId", tranId,
                "timestamp", NtpDateProvider.getAsLong()));

        signParams(parameters);

        final String url = ENDPOINT + "/sapi/v1/margin/loan";

        return restCaller.callForObject(url, HttpMethod.GET, headers, parameters, LoanRepayRecords.class);
    }

    public long repay(String coin, double amount) {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "asset", coin,
                "amount", amount,
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/margin/repay";

        signParams(parameters);
        Map<String, Long> response = restCaller.callForObject(url, HttpMethod.POST, headers, parameters, Map.class);

        return response.get("tranId");
    }

    public LoanRepayRecords repayRecords(String coin, long tranId) {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "asset", coin,
                "txId", tranId,
                "timestamp", NtpDateProvider.getAsLong()));

        signParams(parameters);

        final String url = ENDPOINT + "/sapi/v1/margin/repay";

        return restCaller.callForObject(url, HttpMethod.GET, headers, parameters, LoanRepayRecords.class);
    }

    public long marginTransferCoin(String coin, double amount, MarginTransferType marginTransferType) {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "asset", coin,
                "amount", amount,
                "type", marginTransferType.getNum(),
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/margin/transfer";

        signParams(parameters);
        Map<String, Long> response = restCaller.callForObject(url, HttpMethod.POST, headers, parameters, Map.class);

        return response.get("tranId");

    }

    public OrderResponse marginOrder(String pair, OrderSide side, OrderType orderType, Double quantity, Double quoteOrderQty ,
                                     SideEffectType sideEffectType) {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "symbol", pair,
                "side", side.name(),
                "type", orderType.name(),
                "sideEffectType",sideEffectType.name(),
                "timestamp", NtpDateProvider.getAsLong()));

        if (quoteOrderQty == null && quantity == null) {
            throw new IllegalArgumentException("Params quantity or quoteOrderQty must not be null!");
        }

        if (quantity != null && quoteOrderQty != null) {
            throw new IllegalArgumentException("Only one param of quantity and quoteOrderQty should be not null");
        }

        if (quantity != null) {
            parameters.put("quantity", quantity);
        } else {
            parameters.put("quoteOrderQty", quoteOrderQty);
        }

        final String url = ENDPOINT + "/sapi/v1/margin/order";

        signParams(parameters);
        return restCaller.callForObject(url, HttpMethod.POST, headers, parameters, OrderResponse.class);
    }

    public OrderResponse spotOrder(String pair, OrderSide side, OrderType orderType, Double quantity, Double quoteOrderQty) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("symbol", pair);
        parameters.put("side", side.name());
        parameters.put("type", orderType.name());
        parameters.put("timestamp", NtpDateProvider.getAsLong());

        if (quoteOrderQty == null && quantity == null) {
            throw new IllegalArgumentException("Params quantity or quoteOrderQty must not be null!");
        }

        if (quantity != null && quoteOrderQty != null) {
            throw new IllegalArgumentException("Only one param of quantity and quoteOrderQty should be not null");
        }

        if (quantity != null) {
            parameters.put("quantity", quantity);
        } else {
            parameters.put("quoteOrderQty", quoteOrderQty);
        }

        signParams(parameters);
        final String url = ENDPOINT + "/api/v3/order?" + getTotalParams(parameters);
        return restCaller.callForObject(url, HttpMethod.POST, headers, new HashMap<>(), OrderResponse.class);
    }

    public DepositHistoryObject getDepositUpdate(String transactionHash) {
        LinkedHashMap<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/capital/deposit/hisrec";

        signParams(parameters);
        List<Map<String, Object>> depositHistoryObjectListMap = restCaller.callForObject(url, HttpMethod.GET, headers, parameters, List.class);

        List<DepositHistoryObject> depositHistoryObjectList = OBJECT_MAPPER.convertValue(depositHistoryObjectListMap, new TypeReference<>() {});

        if (!CollectionUtils.isEmpty(depositHistoryObjectList)) {
            List<DepositHistoryObject> filtered = depositHistoryObjectList.stream().filter(depositHistoryObject -> depositHistoryObject.getTxId().equalsIgnoreCase(transactionHash)).collect(Collectors.toList());

            if (!CollectionUtils.isEmpty(filtered)) {
                return filtered.get(0);
            }else {
                throw new ObjectNotFoundException(String.format("DepositHistoryObject for tx %s is not found", transactionHash));
            }
        }
        else {
            throw new ObjectNotFoundException(String.format("DepositHistoryObject for tx %s is not found", transactionHash));
        }
    }

    public MaxBorrowable getMaxBorrowable(String coin) {
        Map<String, Object> parameters = new LinkedHashMap<>(Map.of(
                "asset", coin,
                "timestamp", NtpDateProvider.getAsLong()));

        final String url = ENDPOINT + "/sapi/v1/margin/maxBorrowable";
        signParams(parameters);
        return restCaller.callForObject(url, HttpMethod.GET, headers, parameters, MaxBorrowable.class);
    }

    private void signParams(Map<String, Object> params) {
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

    private String getTotalParams(Map<String, Object> params) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            builder.append(entry.getKey())
            .append("=")
            .append(entry.getValue())
            .append("&");
        }
        builder.setLength(builder.length() - 1);
        return builder.toString();
    }

}
