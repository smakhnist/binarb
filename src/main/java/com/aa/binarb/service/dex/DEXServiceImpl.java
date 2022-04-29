package com.aa.binarb.service.dex;

import java.util.List;
import java.util.Map;

import com.aa.binarb.component.RestCaller;
import com.aa.binarb.service.dex.dto.SwapResponse;
import com.aa.binarb.service.dex.dto.TokenInfoResponse;
import com.aa.binarb.service.dex.dto.TransferResponse;
import com.aa.binarb.service.dex.exception.BlockchainNodesNotResponding;
import com.aa.binarb.util.NetUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;


@Service
@Slf4j
@RequiredArgsConstructor
public class DEXServiceImpl implements DEXService {

    private final RestCaller restCaller;
    private final DexNodeSelector dexNodeSelector;

    public TokenInfoResponse tokenInfo(String tokenId) {
        String url = NetUtil.buildUrl(dexNodeSelector.getActiveNodeEndpoint(), "token_info");

        Map<String, Object> params = Map.of("token_id", tokenId);

        return restCaller.callForObject(url, HttpMethod.POST, new HttpHeaders(), params, TokenInfoResponse.class);
    }

    public SwapResponse swap(String tokenFrom, String tokenTo, double amountIn, Double minAmountOut, String dexTokenId,int deadlineSeconds, Integer gasLimit, Integer gasPrice, List<String> path)
            throws BlockchainNodesNotResponding {
        String url = NetUtil.buildUrl(dexNodeSelector.getActiveNodeEndpoint(), "swap");
        Map<String, Object> params = Map.of("token_from", tokenFrom,
                                            "token_to", tokenTo,
                                            "amount", String.valueOf(amountIn),
                                            "deadline_seconds", String.valueOf(deadlineSeconds),
                                            "min_amount_out", String.valueOf(minAmountOut),
                                            "dex_token_id", dexTokenId,
                                            "gas_limit",String.valueOf(gasLimit),
                                            "gas_price",String.valueOf(gasPrice),
                                            "path",String.join(",", path));
        return restCaller.callForObject(url, HttpMethod.POST, params, SwapResponse.class);
    }

    public TransferResponse transfer(String recipient, String tokenId, double amount, Integer gasLimit, Integer gasPrice) {
        String url = NetUtil.buildUrl(dexNodeSelector.getActiveNodeEndpoint(), "transfer");

        Map<String, Object> params = Map.of("recipient", recipient,
                                            "token_id", tokenId,
                                            "amount", String.valueOf(amount),
                                            "gas_limit", String.valueOf(gasLimit),
                                            "gas_price", String.valueOf(gasPrice));

        return restCaller.callForObject(url, HttpMethod.POST, params, TransferResponse.class);
    }
}
