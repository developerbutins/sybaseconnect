package com.sybaseconnect.mcp.protocol;

import java.util.LinkedHashMap;
import java.util.Map;

public final class McpMessage {
    private final Object id;
    private final String method;
    private final Map<String, Object> params;

    public McpMessage(Object id, String method, Map<String, Object> params) {
        this.id = id;
        this.method = method;
        this.params = params == null ? new LinkedHashMap<String, Object>() : params;
    }

    public Object getId() {
        return id;
    }

    public String getMethod() {
        return method;
    }

    public Map<String, Object> getParams() {
        return params;
    }

    public boolean isNotification() {
        return id == null;
    }
}
