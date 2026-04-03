package com.sybaseconnect.config;

import com.sybaseconnect.db.DriverType;

public final class ConnectionProfile {
    private final String alias;
    private final DriverType driverType;
    private final String host;
    private final int port;
    private final String database;
    private final String user;
    private final String url;
    private final String driverClass;

    public ConnectionProfile(String alias, DriverType driverType, String host, int port,
                             String database, String user, String url, String driverClass) {
        this.alias = alias;
        this.driverType = driverType;
        this.host = host;
        this.port = port;
        this.database = database;
        this.user = user;
        this.url = url;
        this.driverClass = driverClass;
    }

    public String getAlias() {
        return alias;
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

    public String getUser() {
        return user;
    }

    public String getUrl() {
        return url;
    }

    public String getDriverClass() {
        return driverClass;
    }
}

