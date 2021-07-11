package com.aa.ira.common.template;

import java.util.Map;
import java.util.Objects;

public class TemplateUtils {
    public static String parseTemplate(String template, Map<String, Object> placeholders) {
        for (String key : placeholders.keySet()) {
            String stripKey = key.startsWith("${") && key.endsWith("}") ? key.substring(2, key.length() - 1) : key;
            String replacement = Objects.toString(placeholders.get(key), "null");
            template = template.replace("${" + stripKey + "}", replacement);
        }
        return template;
    }
}
