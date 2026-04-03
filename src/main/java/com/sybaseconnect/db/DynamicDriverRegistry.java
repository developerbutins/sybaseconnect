package com.sybaseconnect.db;

import com.sybaseconnect.config.ConfigException;
import com.sybaseconnect.config.ConnectionProfile;
import com.sybaseconnect.config.RuntimeSettings;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

public final class DynamicDriverRegistry {
    private final Map<String, Boolean> loaded = new ConcurrentHashMap<String, Boolean>();

    public void ensureLoaded(ResolvedConnection connection, RuntimeSettings runtimeSettings) {
        ConnectionProfile profile = connection.getProfile();
        String jarPath = profile.getDriverType().resolveJar(runtimeSettings);
        if (jarPath == null || jarPath.trim().isEmpty()) {
            throw new ConfigException("Missing driver jar path for " + profile.getDriverType().getValue());
        }
        File jarFile = new File(jarPath);
        if (!jarFile.exists()) {
            throw new ConfigException("Driver jar not found: " + jarPath);
        }

        String[] driverClasses = profile.getDriverClass() == null || profile.getDriverClass().trim().isEmpty()
                ? profile.getDriverType().defaultDriverClasses()
                : new String[]{profile.getDriverClass().trim()};
        String cacheKey = jarFile.getAbsolutePath() + "|" + join(driverClasses);
        if (loaded.containsKey(cacheKey)) {
            return;
        }
        synchronized (this) {
            if (loaded.containsKey(cacheKey)) {
                return;
            }
            loadDriver(cacheKey, jarFile, driverClasses);
            loaded.put(cacheKey, Boolean.TRUE);
        }
    }

    private void loadDriver(String cacheKey, File jarFile, String[] driverClasses) {
        Exception lastError = null;
        try {
            URLClassLoader loader = new URLClassLoader(
                    new URL[]{jarFile.toURI().toURL()},
                    DynamicDriverRegistry.class.getClassLoader()
            );
            for (String driverClass : driverClasses) {
                try {
                    Class<?> type = Class.forName(driverClass, true, loader);
                    Object instance = type.newInstance();
                    if (!(instance instanceof Driver)) {
                        throw new ConfigException("Class is not a JDBC driver: " + driverClass);
                    }
                    DriverManager.registerDriver(new DriverShim((Driver) instance));
                    return;
                } catch (Exception e) {
                    lastError = e;
                }
            }
        } catch (Exception e) {
            lastError = e;
        }
        throw new ConfigException("Unable to load driver for " + cacheKey + ": "
                + (lastError == null ? "unknown error" : lastError.getMessage()));
    }

    private String join(String[] values) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(values[i]);
        }
        return builder.toString();
    }

    private static final class DriverShim implements Driver {
        private final Driver delegate;

        private DriverShim(Driver delegate) {
            this.delegate = delegate;
        }

        public Connection connect(String url, Properties info) throws SQLException {
            return delegate.connect(url, info);
        }

        public boolean acceptsURL(String url) throws SQLException {
            return delegate.acceptsURL(url);
        }

        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) throws SQLException {
            return delegate.getPropertyInfo(url, info);
        }

        public int getMajorVersion() {
            return delegate.getMajorVersion();
        }

        public int getMinorVersion() {
            return delegate.getMinorVersion();
        }

        public boolean jdbcCompliant() {
            return delegate.jdbcCompliant();
        }

        public Logger getParentLogger() {
            try {
                return delegate.getParentLogger();
            } catch (Exception e) {
                return Logger.getLogger(Logger.GLOBAL_LOGGER_NAME);
            }
        }
    }
}

