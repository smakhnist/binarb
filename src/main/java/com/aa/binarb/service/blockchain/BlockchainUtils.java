package com.aa.binarb.service.blockchain;

import com.aa.binarb.service.blockchain.price.service.BlockchainWebSocketClient;
import org.springframework.util.Base64Utils;
import org.web3j.protocol.Web3jService;
import org.web3j.protocol.websocket.WebSocketService;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.ConnectException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Map;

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

        if (nodeUrl.startsWith("ws")) {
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
}
