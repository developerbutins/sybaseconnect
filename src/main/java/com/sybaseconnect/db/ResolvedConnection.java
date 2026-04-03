package com.sybaseconnect.db;

import com.sybaseconnect.config.ConnectionProfile;

public final class ResolvedConnection {
    private final ConnectionProfile profile;
    private final String password;
    private final String jdbcUrl;

    public ResolvedConnection(ConnectionProfile profile, String password, String jdbcUrl) {
        this.profile = profile;
        this.password = password;
        this.jdbcUrl = jdbcUrl;
    }

    public ConnectionProfile getProfile() {
        return profile;
    }

    public String getPassword() {
        return password;
    }

    public String getJdbcUrl() {
        return jdbcUrl;
    }
}

