package com.sybaseconnect.db;

import com.sybaseconnect.config.AppConfig;
import com.sybaseconnect.config.ConfigException;
import com.sybaseconnect.config.ConnectionProfile;

import java.util.Locale;
import java.util.Map;
import java.util.Properties;

public final class ConnectionResolver {
    private final AppConfig config;

    public ConnectionResolver(AppConfig config) {
        this.config = config;
    }

    public ResolvedConnection resolve(String alias, String cliPassword) {
        return resolve(alias, cliPassword, System.getenv());
    }

    public ResolvedConnection resolve(String alias, String cliPassword, Map<String, String> env) {
        String effectiveAlias = alias;
        if (effectiveAlias == null || effectiveAlias.trim().isEmpty()) {
            effectiveAlias = config.getDefaultConnection();
        }

        ConnectionProfile profile = config.getConnections().get(effectiveAlias);
        if (profile == null) {
            throw new ConfigException("Unknown connection alias: " + effectiveAlias);
        }

        String password = firstNonBlank(
                cliPassword,
                env.get(aliasPasswordKey(effectiveAlias)),
                env.get("SYBASE_PASSWORD"),
                config.getSecrets().getProperty("secret." + effectiveAlias + ".password")
        );
        if (password == null) {
            throw new ConfigException("Missing password for alias " + effectiveAlias
                    + ". Set --password, " + aliasPasswordKey(effectiveAlias)
                    + ", SYBASE_PASSWORD, or secret." + effectiveAlias + ".password");
        }

        String url = profile.getUrl();
        if (url == null || url.trim().isEmpty()) {
            url = profile.getDriverType().buildUrl(profile);
        }
        return new ResolvedConnection(profile, password, url);
    }

    public static String aliasPasswordKey(String alias) {
        return "SYBASE_PASSWORD_" + alias.toUpperCase(Locale.ENGLISH).replaceAll("[^A-Z0-9]", "_");
    }

    public static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value;
            }
        }
        return null;
    }
}

