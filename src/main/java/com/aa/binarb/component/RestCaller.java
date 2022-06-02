package com.aa.binarb.component;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@RequiredArgsConstructor
public class RestCaller {

    @Getter
    private final RestTemplate restTemplate;

    public <T> ResponseEntity<T> callForEntity(String url, HttpMethod httpMethod, HttpHeaders headers, Map<String, Object> parameters, Class<T> responseClass) {
        ResponseEntity<T> response;

        List<String> pathVars = getPathVars(url);
        switch (httpMethod) {
            case GET:
                URI uriExpandedWithPathVars = expandWithPathVars(url, parameters);
                // expand with get parameters
                UriComponentsBuilder uriComponentsBuilder = UriComponentsBuilder.fromUri(uriExpandedWithPathVars);
                for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                    String paramName = entry.getKey();
                    Object value = entry.getValue();
                    if (!pathVars.contains(paramName)) {
                        if (value instanceof Collection) {
                            uriComponentsBuilder.queryParam(paramName, (Collection<?>) value);
                        } else {
                            uriComponentsBuilder.queryParam(paramName, value);
                        }
                    }
                }
                String getUrl = uriComponentsBuilder.toUriString();
                response = restTemplate.exchange(getUrl, httpMethod, new HttpEntity<>(headers), responseClass);
                break;
            case POST:
                MultiValueMap<String, Object> multiValueParametersMap = new LinkedMultiValueMap<>();
                for (Map.Entry<String, Object> entry : parameters.entrySet()) {
                    String paramName = entry.getKey();
                    if (!pathVars.contains(paramName)) {
                        multiValueParametersMap.add(paramName, entry.getValue());
                    }
                }
                HttpEntity<MultiValueMap<String, Object>> requestEntity = new HttpEntity<>(multiValueParametersMap, headers);
                response = restTemplate.postForEntity(expandWithPathVars(url, parameters), requestEntity, responseClass);
                break;
            default:
                throw new IllegalArgumentException("unsupported http method" + httpMethod);
        }
        return response;
    }

    public <T> T callForObject(String url, HttpMethod httpMethod, Map<String, Object> parameters, Class<T> responseClass) {
        return callForEntity(url, httpMethod, new HttpHeaders(), parameters, responseClass).getBody();
    }

    public <T> T callForObject(String url, HttpMethod httpMethod, HttpHeaders headers, Map<String, Object> parameters, Class<T> responseClass) {
        return callForEntity(url, httpMethod, headers, parameters, responseClass).getBody();
    }

    private URI expandWithPathVars(String url, Map<String, Object> parameters) {
        return UriComponentsBuilder.fromUriString(url).buildAndExpand(parameters).toUri();
    }

    private List<String> getPathVars(String url) {
        List<String> pathVars = new ArrayList<>();
        UriComponents uriComponents = UriComponentsBuilder.fromUriString(url).build();
        for (String pathSegment : uriComponents.getPathSegments()) {
            if (pathSegment.startsWith("{") && pathSegment.endsWith(("}"))) {
                pathVars.add(pathSegment.substring(1, pathSegment.length() - 1));
            }
        }
        return pathVars;
    }
}
