package com.sybaseconnect.db;

import com.sybaseconnect.config.ConfigException;
import com.sybaseconnect.config.ConnectionProfile;
import com.sybaseconnect.config.RuntimeSettings;

public enum DriverType {
    JCONNECT("jconnect", new String[]{
            "com.sybase.jdbc4.jdbc.SybDriver",
            "com.sybase.jdbc3.jdbc.SybDriver",
            "com.sybase.jdbc2.jdbc.SybDriver"
    }) {
        @Override
        public String buildUrl(ConnectionProfile profile) {
            return "jdbc:sybase:Tds:" + profile.getHost() + ":" + profile.getPort() + "/" + profile.getDatabase();
        }

        @Override
        public String resolveJar(RuntimeSettings runtimeSettings) {
            return runtimeSettings.getJconnectJar();
        }
    },
    JTDS("jtds", new String[]{
            "net.sourceforge.jtds.jdbc.Driver"
    }) {
        @Override
        public String buildUrl(ConnectionProfile profile) {
            return "jdbc:jtds:sybase://" + profile.getHost() + ":" + profile.getPort() + "/" + profile.getDatabase();
        }

        @Override
        public String resolveJar(RuntimeSettings runtimeSettings) {
            return runtimeSettings.getJtdsJar();
        }
    };

    private final String value;
    private final String[] driverClasses;

    DriverType(String value, String[] driverClasses) {
        this.value = value;
        this.driverClasses = driverClasses;
    }

    public abstract String buildUrl(ConnectionProfile profile);

    public abstract String resolveJar(RuntimeSettings runtimeSettings);

    public String[] defaultDriverClasses() {
        return driverClasses;
    }

    public String getValue() {
        return value;
    }

    public static DriverType fromValue(String value) {
        for (DriverType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        throw new ConfigException("Unsupported driver: " + value);
    }
}
