package com.sybaseconnect.config;

import com.sybaseconnect.db.DriverType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ConnectionProfile {
    private final String alias;
    private final String label;
    private final String environment;
    private final DriverType driverType;
    private final String host;
    private final int port;
    private final String database;
    private final List<String> allowedDatabases;
    private final String user;
    private final String url;
    private final String driverClass;

    public ConnectionProfile(String alias, DriverType driverType, String host, int port,
                             String database, String user, String url, String driverClass) {
        this(alias, alias, null, driverType, host, port, database, Collections.singletonList(database), user, url, driverClass);
    }

    public ConnectionProfile(String alias, String label, String environment, DriverType driverType, String host, int port,
                             String database, List<String> allowedDatabases, String user, String url, String driverClass) {
        this.alias = alias;
        this.label = label == null || label.trim().isEmpty() ? alias : label.trim();
        this.environment = environment == null || environment.trim().isEmpty() ? null : environment.trim();
        this.driverType = driverType;
        this.host = host;
        this.port = port;
        this.database = database;
        this.allowedDatabases = Collections.unmodifiableList(new ArrayList<String>(normalizeDatabases(allowedDatabases, database)));
        this.user = user;
        this.url = url;
        this.driverClass = driverClass;
    }

    public String getAlias() {
        return alias;
    }

    public String getLabel() {
        return label;
    }

    public String getEnvironment() {
        return environment;
    }

    public DriverType getDriverType() {
        return driverType;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getDatabase() {
        return database;
    }

    public List<String> getAllowedDatabases() {
        return allowedDatabases;
    }

    public String getUser() {
        return user;
    }

    public String getUrl() {
        return url;
    }

    public String getDriverClass() {
        return driverClass;
    }

    private static List<String> normalizeDatabases(List<String> databases, String fallbackDatabase) {
        List<String> normalized = new ArrayList<String>();
        if (databases != null) {
            for (String database : databases) {
                if (database != null && !database.trim().isEmpty() && !normalized.contains(database.trim())) {
                    normalized.add(database.trim());
                }
            }
        }
        if (normalized.isEmpty() && fallbackDatabase != null && !fallbackDatabase.trim().isEmpty()) {
            normalized.add(fallbackDatabase.trim());
        }
        return normalized;
    }
}

