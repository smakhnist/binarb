package com.aa.binarb.service.dex;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.aa.binarb.component.RestCallerService;
import com.aa.binarb.service.dex.dto.DexPriceResponse;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.dex.dto.TransferResponse;
import com.aa.binarb.service.dex.exception.BlockchainNodesNotResponding;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;


@Service
@Slf4j
@RequiredArgsConstructor
public class DEXServiceImpl implements DEXService {

    private final RestCallerService restCallerService;

    @Value("${dex.service.endpoint.primary}")
    private String PRIMARY_SERVICE_ENDPOINT;

    @Value("${dex.service.endpoint.secondary}")
    private String SECONDARY_SERVICE_ENDPOINT;

    public TokenInfoResponse tokenInfo(String tokenId) {
        String url = NetUtil.buildUrl(getActiveNodeEndpoint(), "token_info");

        Map<String, Object> params = Map.of("token_id", tokenId);

        return restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, TokenInfoResponse.class);
    }

    public List<DexPriceResponse> getBidOffer(String tokenId, String currencyTokenId, double[] amounts, String dexTokenId) {
        String url = NetUtil.buildUrl(getActiveNodeEndpoint(), "price");

        List<DexPriceResponse> resultList = new ArrayList<>(amounts.length);
        for (double amount : amounts) {
            long requestTime = System.currentTimeMillis();
            final Map<String, Object> params = Map.of("token_id", tokenId, "currency_token_id", currencyTokenId, "amount", String.valueOf(amount), "offer_side", "0", "dex_token_id", dexTokenId);
            DexPriceResponse response = restCallerService.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, DexPriceResponse.class);
            response.setAmount(amount);
            response.setRequestTime(requestTime);
            response.setApiResponseTime(System.currentTimeMillis());
            resultList.add(response);
        }

        return resultList;
    }

    public SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, String dexTokenId,int deadlineSeconds, Integer gasLimit, Integer gasPrice)
            throws BlockchainNodesNotResponding {
        String url = NetUtil.buildUrl(getActiveNodeEndpoint(), "swap");
        Map<String, Object> params = Map.of("token_from", tokenFrom,
                                            "token_to", tokenTo,
                                            "amount", String.valueOf(amountIn),
                                            "deadline_seconds", String.valueOf(deadlineSeconds),
                                            "min_amount_out", String.valueOf(minAmountOut),
                                            "dex_token_id", dexTokenId,
                                            "gas_limit",String.valueOf(gasLimit),
                                            "gas_price",String.valueOf(gasPrice));
        return restCallerService.callForObject(url, HttpMethod.POST, params, SwapResponse.class);
    }

    public TransferResponse transfer(String recipient, String tokenId, double amount, Integer gasLimit, Integer gasPrice) {
        String url = NetUtil.buildUrl(getActiveNodeEndpoint(), "transfer");

        Map<String, Object> params = Map.of("recipient", recipient,
                                            "token_id", tokenId,
                                            "amount", String.valueOf(amount),
                                            "gas_limit", String.valueOf(gasLimit),
                                            "gas_price", String.valueOf(gasPrice));

        return restCallerService.callForObject(url, HttpMethod.POST, params, TransferResponse.class);
    }

    private String getActiveNodeEndpoint() {
        List<String> nodesApiPool = List.of(PRIMARY_SERVICE_ENDPOINT, Optional.ofNullable(SECONDARY_SERVICE_ENDPOINT).orElse(""));
        for (String endpoint : nodesApiPool) {
            if (StringUtils.isNotEmpty(endpoint)) {
                try {
                    String response = restCallerService.callForObject(NetUtil.buildUrl(endpoint, "health-check"), HttpMethod.GET, Map.of(), String.class);
                    if (Boolean.parseBoolean(response)) {
                        return endpoint;
                    }
                } catch (Exception e) {
                    log.error("Error on health-check for {}", endpoint, e);
                }
            }
        }
        throw new BlockchainNodesNotResponding(nodesApiPool);
    }
}
