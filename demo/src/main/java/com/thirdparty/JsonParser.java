package com.thirdparty;

import java.util.LinkedHashMap;
import java.util.Map;

public class JsonParser {
    public static String toJson(Map<String, Object> data) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : data.entrySet()) {
            if (!first) sb.append(",");
            first = false;
            sb.append("\"").append(e.getKey()).append("\":");
            Object v = e.getValue();
            if (v instanceof String) {
                sb.append("\"").append(v).append("\"");
            } else {
                sb.append(v);
            }
        }
        sb.append("}");
        return sb.toString();
    }

    public static Map<String, Object> fromJson(String json) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (json == null || json.length() < 2) return result;
        String inner = json.substring(1, json.length() - 1);
        if (inner.isEmpty()) return result;
        for (String pair : inner.split(",")) {
            String[] kv = pair.split(":", 2);
            if (kv.length == 2) {
                String k = kv[0].trim().replaceAll("^\"|\"$", "");
                String v = kv[1].trim().replaceAll("^\"|\"$", "");
                result.put(k, v);
            }
        }
        return result;
    }
}
