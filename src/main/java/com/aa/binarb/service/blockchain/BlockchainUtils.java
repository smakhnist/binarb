package com.aa.binarb.service.blockchain;

import com.aa.binarb.domain.DexInfo;
import okhttp3.OkHttpClient;
import org.springframework.util.Base64Utils;
import org.springframework.util.StringUtils;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.DynamicBytes;
import org.web3j.crypto.Hash;
import org.web3j.crypto.Keys;
import org.web3j.protocol.Web3jService;
import org.web3j.protocol.http.HttpService;
import org.web3j.protocol.websocket.WebSocketService;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.net.ConnectException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.web3j.utils.Numeric;

public class BlockchainUtils {

    private final static int WEBSOCKET_RECONNECT_TIMEOUT_SECONDS = 5;


    public static BigInteger toWei(double amount, int decimals) {
        BigDecimal number = new BigDecimal(amount, MathContext.DECIMAL64);
        return number.multiply(BigDecimal.TEN.pow(decimals)).toBigInteger();
    }

    public static double fromWei(BigInteger wei, int decimals) {
        return new BigDecimal(wei).divide(BigDecimal.TEN.pow(decimals)).doubleValue();
    }

    public static Web3jService getWeb3jService(String nodeUrl, String nodeLogin, String nodePass) {
        Web3jService service;
        if (nodeUrl.startsWith("http")) {
            OkHttpClient.Builder clientBuilder = new OkHttpClient.Builder();
            if (StringUtils.hasLength(nodeLogin)) {
                clientBuilder.authenticator((route, response) -> {
                    String credential = okhttp3.Credentials.basic(nodeLogin, nodePass);
                    return response.request().newBuilder().header("Authorization", credential).build();
                });
            }
            service = new HttpService(nodeUrl, clientBuilder.build(), false);

        } else if (nodeUrl.startsWith("ws")) {
            Map<String, String> headers = new HashMap<>();
            String authString = "Basic " + Base64Utils.encodeToString(String.format("%s:%s", nodeLogin, nodePass).getBytes());
            headers.put("Authorization", authString);

            URI uri;
            try {
                uri = new URI(nodeUrl);
            } catch (URISyntaxException e) {
                throw new IllegalArgumentException(String.format("Invalid ws address: %s", nodeUrl), e);
            }

            BlockchainWebSocketClient webSocketClient = new BlockchainWebSocketClient(uri, headers, WEBSOCKET_RECONNECT_TIMEOUT_SECONDS);
            WebSocketService webSocketService = new WebSocketService(webSocketClient, false);

            try {
                webSocketService.connect();
            }catch (ConnectException e) {
                throw new IllegalStateException(String.format("Can't connect to ws: %s", nodeUrl), e);
            }

            service = webSocketService;
        } else {
            throw new IllegalArgumentException(String.format("Invalid node address: %s", nodeUrl));
        }

        return service;
    }

    public static String buildPackedPath(List<Integer> fees, List<String> path) {
        StringBuilder packed = new StringBuilder();
        if (fees.size() + 1 != path.size()) {
            throw new IllegalArgumentException(String.format("Size of fees must be less than one than the size of path. Fees size:%s Path size:%s", fees.size(), path.size()));
        }

        packed.append(Numeric.cleanHexPrefix(path.get(0)));

        for (int i = 0; i < path.size() - 1; i++) {
            String from = path.get(i);
            int fee = fees.get(i);
            String to = path.get(i + 1);
            packed.append(Numeric.toHexStringNoPrefixZeroPadded( BigInteger.valueOf(fee), 6));
            packed.append(Numeric.cleanHexPrefix(to));
        }
        return Numeric.prependHexPrefix(packed.toString());
    }


    private static List<String> sortTokens(String tokenA, String tokenB) {
        List<String> tokens = Arrays.asList(Keys.toChecksumAddress(tokenA), Keys.toChecksumAddress(tokenB));
        if (Numeric.decodeQuantity(tokenA).compareTo(Numeric.decodeQuantity(tokenB)) >= 0) {
            Collections.reverse(tokens);
        }
        return tokens;
    }

    public static String computePoolAddress(String tokenA, String tokenB, int fee, DexInfo dexInfo) {
        List<String> tokens = sortTokens(tokenA, tokenB);
        
        StringBuilder packed = new StringBuilder();
        packed.append("ff");
        packed.append(Numeric.cleanHexPrefix(dexInfo.getDeployerTokenId()));
        packed.append(Numeric.cleanHexPrefix(Hash.sha3(Numeric.cleanHexPrefix(new Address(256, tokens.get(0)).toString()) + Numeric.cleanHexPrefix(new Address(256, tokens.get(1)).toString()) + Numeric.toHexStringNoPrefixZeroPadded( BigInteger.valueOf(fee), 64))));
        packed.append(Numeric.cleanHexPrefix(dexInfo.getInitCodeHash()));

        return Keys.toChecksumAddress(Numeric.prependHexPrefix(Numeric.cleanHexPrefix(Hash.sha3(packed.toString())).substring(24)));
    }
}
