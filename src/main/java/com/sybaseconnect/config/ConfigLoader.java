package com.sybaseconnect.config;

import com.sybaseconnect.db.DriverType;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

public final class ConfigLoader {
    public AppConfig load(String configPath, String secretsPath) {
        File configFile = resolveConfigFile(configPath);
        Properties properties = loadProperties(configFile, true);
        Properties secrets = loadProperties(resolveSecretsFile(secretsPath, configFile), false);

        RuntimeSettings runtime = new RuntimeSettings(
                trim(properties.getProperty("runtime.javaHome")),
                trim(properties.getProperty("runtime.jconnectJar")),
                trim(properties.getProperty("runtime.jtdsJar"))
        );

        String defaultConnection = trim(properties.getProperty("app.defaultConnection"));
        if (defaultConnection == null || defaultConnection.isEmpty()) {
            throw new ConfigException("Missing app.defaultConnection");
        }

        Set<String> aliases = discoverAliases(properties);
        if (aliases.isEmpty()) {
            throw new ConfigException("No conn.<alias>.* entries found");
        }

        Map<String, ConnectionProfile> connections = new LinkedHashMap<String, ConnectionProfile>();
        for (String alias : aliases) {
            validateNoPublicPassword(properties, alias);
            connections.put(alias, loadConnection(properties, alias));
        }

        if (!connections.containsKey(defaultConnection)) {
            throw new ConfigException("Default connection alias not found: " + defaultConnection);
        }

        return new AppConfig(runtime, defaultConnection, connections, secrets);
    }

    private ConnectionProfile loadConnection(Properties properties, String alias) {
        String prefix = "conn." + alias + ".";
        DriverType driverType = DriverType.fromValue(required(properties, prefix + "driver"));
        String url = trim(properties.getProperty(prefix + "url"));
        String host = trim(properties.getProperty(prefix + "host"));
        String portText = trim(properties.getProperty(prefix + "port"));
        String database = trim(properties.getProperty(prefix + "database"));
        String user = required(properties, prefix + "user");
        String driverClass = trim(properties.getProperty(prefix + "driverClass"));
        String label = trim(properties.getProperty(prefix + "label"));
        String environment = trim(properties.getProperty(prefix + "environment"));
        List<String> allowedDatabases = splitCsv(properties.getProperty(prefix + "allowedDatabases"));
        int port = 0;

        if (url == null || url.isEmpty()) {
            if (host == null || host.isEmpty()) {
                throw new ConfigException("Missing " + prefix + "host");
            }
            if (database == null || database.isEmpty()) {
                throw new ConfigException("Missing " + prefix + "database");
            }
            if (portText == null || portText.isEmpty()) {
                throw new ConfigException("Missing " + prefix + "port");
            }
            try {
                port = Integer.parseInt(portText);
            } catch (NumberFormatException e) {
                throw new ConfigException("Invalid port for " + alias + ": " + portText);
            }
        }

        return new ConnectionProfile(alias, label, environment, driverType, host, port, database, allowedDatabases, user, url, driverClass);
    }

    private File resolveConfigFile(String path) {
        if (path != null && !path.trim().isEmpty()) {
            return new File(path.trim());
        }
        return new File("conf/app.properties");
    }

    private File resolveSecretsFile(String path, File configFile) {
        if (path != null && !path.trim().isEmpty()) {
            return new File(path.trim());
        }
        File parent = configFile.getParentFile();
        if (parent == null) {
            return new File("conf/secrets.properties");
        }
        return new File(parent, "secrets.properties");
    }

    private Properties loadProperties(File file, boolean required) {
        Properties properties = new Properties();
        if (!file.exists()) {
            if (required) {
                throw new ConfigException("Configuration file not found: " + file.getPath());
            }
            return properties;
        }
        try {
            FileInputStream input = new FileInputStream(file);
            try {
                properties.load(input);
            } finally {
                input.close();
            }
        } catch (IOException e) {
            throw new ConfigException("Cannot read " + file.getPath() + ": " + e.getMessage());
        }
        return properties;
    }

    private Set<String> discoverAliases(Properties properties) {
        Set<String> aliases = new LinkedHashSet<String>();
        for (String key : properties.stringPropertyNames()) {
            if (!key.startsWith("conn.")) {
                continue;
            }
            String remainder = key.substring("conn.".length());
            int dot = remainder.indexOf('.');
            if (dot <= 0) {
                continue;
            }
            aliases.add(remainder.substring(0, dot));
        }
        return aliases;
    }

    private void validateNoPublicPassword(Properties properties, String alias) {
        String key = "conn." + alias + ".password";
        if (properties.containsKey(key)) {
            throw new ConfigException("Password must not be stored in app.properties: " + key);
        }
    }

    private String required(Properties properties, String key) {
        String value = trim(properties.getProperty(key));
        if (value == null || value.isEmpty()) {
            throw new ConfigException("Missing " + key);
        }
        return value;
    }

    private List<String> splitCsv(String raw) {
        List<String> values = new ArrayList<String>();
        String trimmed = trim(raw);
        if (trimmed == null || trimmed.isEmpty()) {
            return values;
        }
        String[] parts = trimmed.split(",");
        for (int i = 0; i < parts.length; i++) {
            String item = trim(parts[i]);
            if (item != null && !item.isEmpty() && !values.contains(item)) {
                values.add(item);
            }
        }
        return values;
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }
}

