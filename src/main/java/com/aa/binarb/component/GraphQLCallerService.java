package com.aa.binarb.component;

import java.io.UncheckedIOException;
import java.util.Map;

import com.aa.ira.common.template.TemplateUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@RequiredArgsConstructor
public class GraphQLCallerService {
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public <T> T callForObject(String url, String queryTemplate, Map<String, Object> params, Class<T> responseClass, String extractPath) {
        String query = TemplateUtils.parseTemplate(queryTemplate, params);
        String wrappedQuery = wrapQuery(query);
        String content = restTemplate.postForObject(url, wrappedQuery, String.class);

        try {
            Map map = objectMapper.readValue(content, Map.class);
            String[] split = extractPath.split("/");
            for (int i = 0; i < split.length - 1; i++) {
                String extractPathElement = split[i];
                map = (Map) map.get(extractPathElement);
            }
            Object lastValue = map.get(split[split.length - 1]);
            return objectMapper.convertValue(lastValue, responseClass);
        } catch (JsonProcessingException jpe) {
            throw new UncheckedIOException(jpe);
        }
    }

    private String wrapQuery(String query) {
        String wrapped = query.replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n");

        return "{\"query\" : \"" + wrapped + "\"}";
    }
}
