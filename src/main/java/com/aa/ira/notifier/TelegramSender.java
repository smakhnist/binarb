package com.aa.ira.notifier;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.StringJoiner;
import javax.annotation.PostConstruct;

import com.aa.ira.notifier.exception.DeliveryException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Created by katerina on 11-Apr-2020.
 */
@Slf4j
@Component
public class TelegramSender implements NotificationSender {

    private static final String TELEGRAM_BOT_API_URL_FORMAT = "https://api.telegram.org/bot%s/";

    private static final String HTTP_GET = "GET";
    private static final String HTTP_POST = "POST";

    private static final String GET_ME_METHOD_NAME = "getMe";
    private static final String SEND_MESSAGE_METHOD_NAME = "sendMessage";

    private static final int MAX_MESSAGE_LENGTH = 4096;

    @Value("${aa.notifier.telegram.bot}")
    private String botName;
    @Value("${aa.notifier.telegram.token}")
    private String botToken;

    private String botApiUrl;

    @PostConstruct
    private void postConstruct() {
        this.botApiUrl = String.format(TELEGRAM_BOT_API_URL_FORMAT, botToken);
        try {
            sendBotApiRequest(GET_ME_METHOD_NAME, HTTP_GET);
        } catch (IOException e) {
            throw new IllegalStateException(String.format("Telegram bot %s testing is unsuccessful, %s", botName, e.getMessage()));
        }
    }

    public void sendMessageQuietly(String chatId, String message) {
        try {
            sendMessage(chatId, message);
        } catch (DeliveryException e) {
            log.error(e.getMessage(), e);
        }
    }

    public void sendMessage(String chatId, String message) throws DeliveryException {
        try {
            if (message.length() > MAX_MESSAGE_LENGTH) {
                throw new IllegalArgumentException("Message can't be sent, max message length exceeded");
            }

            Map<String, String> params = new HashMap<>();
            params.put("chat_id", chatId);
            params.put("text", message);
            sendBotApiRequest(SEND_MESSAGE_METHOD_NAME, HTTP_POST, params);
        } catch (Exception ex) {
            throw new DeliveryException(ex.getMessage());
        }
    }

    private Map<String, Object> sendBotApiRequest(String methodName, String method) throws IOException {
        return sendBotApiRequest(methodName, method, new HashMap<>());
    }

    private Map<String, Object> sendBotApiRequest(String methodName, String method, Map<String, String> params) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(botApiUrl + methodName).openConnection();
        connection.setRequestMethod(method);
        connection.setDoOutput(true);

        if (!params.isEmpty()) {
            StringJoiner stringJoiner = new StringJoiner("&");
            for (Map.Entry<String, String> entry : params.entrySet()) {
                stringJoiner.add(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8.toString()) + "="
                        + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8.toString()));
            }
            int requestLen = stringJoiner.length();

            connection.setFixedLengthStreamingMode(requestLen);

            try (OutputStreamWriter outputStreamWriter = new OutputStreamWriter(connection.getOutputStream())) {
                outputStreamWriter.write(stringJoiner.toString());
                outputStreamWriter.flush();
            }
        }

        int responseCode = connection.getResponseCode();
        if (responseCode == HttpURLConnection.HTTP_OK) {
            try (InputStream responseInputStream = connection.getInputStream()) {
                Map<String, Object> response = new ObjectMapper().readValue(responseInputStream, new TypeReference<HashMap<String, Object>>() {
                });
                if (!(Boolean) response.get("ok")) {
                    throw new IOException(String.format("Telegram bot responded with error. Response: %s", response.toString()));
                }
                return response;
            }
        } else {
            throw new IllegalStateException(String.format("Telegram bot api return http code '%s' (not 200). Message wont be delivered!", responseCode));
        }
    }
}
