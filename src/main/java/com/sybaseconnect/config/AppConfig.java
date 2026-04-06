package com.sybaseconnect.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public final class AppConfig {
    private final RuntimeSettings runtimeSettings;
    private final String defaultConnection;
    private final Map<String, ConnectionProfile> connections;
    private final Properties secrets;

    public AppConfig(RuntimeSettings runtimeSettings, String defaultConnection,
                     Map<String, ConnectionProfile> connections, Properties secrets) {
        this.runtimeSettings = runtimeSettings;
        this.defaultConnection = defaultConnection;
        this.connections = Collections.unmodifiableMap(new LinkedHashMap<String, ConnectionProfile>(connections));
        this.secrets = secrets;
    }

    public RuntimeSettings getRuntimeSettings() {
        return runtimeSettings;
    }

    public String getDefaultConnection() {
        return defaultConnection;
    }

    public Map<String, ConnectionProfile> getConnections() {
        return connections;
    }

    public List<ConnectionProfile> getConnectionList() {
        return Collections.unmodifiableList(new ArrayList<ConnectionProfile>(connections.values()));
    }

    public ConnectionProfile getConnection(String alias) {
        return connections.get(alias);
    }

    public Properties getSecrets() {
        return secrets;
    }
}

