package com.aa.binarb.util;

public final class NetUtil {
    public static String buildUrl(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            String stripSlash = part.endsWith("/") ? part.substring(0, part.length() - 1) : part;
            stripSlash = stripSlash.startsWith("/") ? stripSlash.substring(1) : stripSlash;
            sb.append(stripSlash);
            if (i < parts.length - 1) {
                sb.append("/");
            }
        }
        return sb.toString();
    }
}