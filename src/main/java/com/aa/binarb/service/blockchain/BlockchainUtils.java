package com.aa.binarb.service.blockchain;

import com.aa.binarb.domain.DexInfo;
import okhttp3.OkHttpClient;
import org.springframework.util.Base64Utils;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.web3j.abi.TypeEncoder;
import org.web3j.abi.datatypes.Bytes;
import org.web3j.abi.datatypes.DynamicStruct;
import org.web3j.abi.datatypes.Uint;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.abi.datatypes.generated.Bytes1;
import org.web3j.abi.datatypes.generated.Bytes2;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint160;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Hash;
import org.web3j.crypto.Keys;
import org.web3j.protocol.Web3jService;
import org.web3j.protocol.http.HttpService;
import org.web3j.protocol.websocket.WebSocketService;

import java.math.BigDecimal;
import java.math.BigInteger;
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
        BigDecimal number = new BigDecimal(amount);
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

    public static String pairFor(String tokenA, String tokenB, DexInfo dexInfo) {
        List<String> tokens = sortTokens(tokenA, tokenB);
        StringBuilder packed = new StringBuilder();
        packed.append("ff");
        packed.append(Numeric.cleanHexPrefix(dexInfo.getFactoryContractTokenId()));
        packed.append(Numeric.cleanHexPrefix(Hash.sha3(Numeric.cleanHexPrefix(tokens.get(0) + Numeric.cleanHexPrefix(tokens.get(1))))));
        packed.append(Numeric.cleanHexPrefix(dexInfo.getPairInitHash()));

        return Keys.toChecksumAddress(Numeric.prependHexPrefix(Numeric.cleanHexPrefix(Hash.sha3(packed.toString())).substring(24)));
    }

    private static List<String> sortTokens(String tokenA, String tokenB) {
        List<String> tokens = Arrays.asList(Keys.toChecksumAddress(tokenA), Keys.toChecksumAddress(tokenB));
        if (Numeric.decodeQuantity(tokenA).compareTo(Numeric.decodeQuantity(tokenB)) >= 0) {
            Collections.reverse(tokens);
        }
        return tokens;
    }
}
