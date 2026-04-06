package com.sybaseconnect.mcp.protocol;

import com.sybaseconnect.mcp.json.JsonParser;

import java.util.LinkedHashMap;
import java.util.Map;

public final class McpMessages {
    private McpMessages() {
    }

    public static McpMessage parse(String line) {
        Object parsed = JsonParser.parse(line);
        if (!(parsed instanceof Map)) {
            throw new IllegalArgumentException("JSON-RPC payload must be an object");
        }
        Map map = (Map) parsed;
        Object method = map.get("method");
        if (!(method instanceof String)) {
            throw new IllegalArgumentException("JSON-RPC method is required");
        }
        Object params = map.get("params");
        Map<String, Object> paramMap = new LinkedHashMap<String, Object>();
        if (params instanceof Map) {
            paramMap.putAll((Map<String, Object>) params);
        }
        return new McpMessage(map.get("id"), (String) method, paramMap);
    }

    public static Map<String, Object> success(Object id, Object result) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("jsonrpc", "2.0");
        payload.put("id", id);
        payload.put("result", result);
        return payload;
    }

    public static Map<String, Object> error(Object id, int code, String message) {
        Map<String, Object> error = new LinkedHashMap<String, Object>();
        error.put("code", Integer.valueOf(code));
        error.put("message", message);
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("jsonrpc", "2.0");
        payload.put("id", id);
        payload.put("error", error);
        return payload;
    }
}
